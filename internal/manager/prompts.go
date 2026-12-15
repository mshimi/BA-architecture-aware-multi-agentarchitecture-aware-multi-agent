package manager

import (
	"encoding/json"
	"fmt"
	"sort"
	"strings"

	"multi_agent/internal/agents"
	"multi_agent/internal/orchestration"
)

// instructions is the manager's system text. Like the workers' it does not
// name the Repository Intelligence tools: both conditions of the
// experiment get the same text, and only the tools differ.
const instructions = "You are the team manager of a software team. You get a task from a user and plan the work for the workers; " +
	"you do not change code yourself. First find out with your tools which part of the repository the task concerns: " +
	"the modules, files, types, methods and tests. Then plan the tasks: each task has one worker role, a goal the worker can do " +
	"without asking, the facts you found that the worker needs, and the tasks it depends on. " + factsInstruction + " Keep the plan small: usually one " +
	"coder task, then one tester task that depends on it, and only what the task needs; plan no optional improvements, " +
	"documentation or refactorings the task did not ask for. The tester runs the test classes you name in its expected_output, " +
	"plus the project's architecture test; name test classes, never packages or wildcards, and plan no new tests unless the " +
	"user's task asks for them. " + decisionPolicy + " " +
	agents.OneStepRule + " Hand in the plan with finish."

// decisionRule is the rule for every open decision. The policy and the
// arbiter's answer both carry it word for word, and nothing else of design:
// the arbiter must add no information the manager of the other condition
// did not have from the start. "Do the task as stated" closes the way out
// that two recorded question lists offered (leave the class where it is
// and report the task as not doable).
const decisionRule = "do the task as stated; keep the behavior and the module rules as they are, and change the least outside what the task names"

// decisionPolicy is in the manager's instructions in every mode.
const decisionPolicy = "When the task leaves something open, decide it yourself and write the decision down as an assumption. " +
	"The rule for every such decision: " + decisionRule + ". Ask questions only if you cannot decide under this rule; " +
	"you will get one answer and then plan. To ask, plan no tasks and list your questions in unresolved_questions."

// questionsReceivedText answers the finish call of a planning that handed
// in questions; the arbiter's message follows it.
const questionsReceivedText = "questions received; the answers follow"

// arbiterMessage answers a manager's questions (the escalation branch of
// the book, ch. 7): it repeats them and the rule, and asks for the plan.
// It is text, not a model, the same in every mode, and adds nothing the
// manager did not have. budget is what the manager has left.
func arbiterMessage(questions []string, budget agents.Budget) string {
	var text strings.Builder
	text.WriteString("You asked:\n")
	for _, question := range questions {
		text.WriteString("- " + question + "\n")
	}
	text.WriteString("There is no one to ask. Apply the rule you were given: " + decisionRule + ". " +
		"Decide, write your decisions down as assumptions, and plan now.\n")
	fmt.Fprintf(&text, "Budget: at most %d more model calls.", budget.MaxSteps)
	return text.String()
}

// factsInstruction asks the manager for the typed part of each task. The
// example shows the shape once: a larger finish schema makes it likelier
// that the model writes its call as text (milestone 1, risk section).
const factsInstruction = "Fill each task's facts with what you found: every existing file the coder will edit, delete or move, " +
	"with its role and a plain path, and the tests that must pass afterwards in expected_output, as fully qualified class names. " +
	"The coder starts with exactly these files; what is not in the list it must find itself, so make the list complete. " +
	"Use context for the reasons and the constraints, not for file lists. A coder task looks like this: " +
	`{"id": "T1", "role": "coder", "goal": "Move OrderMapper from order to shared and update its users.", ` +
	`"context": "shared must not depend on order.", "facts": {"files": [` +
	`{"path": "src/main/java/com/shop/order/OrderMapper.java", "role": "move", "to": "src/main/java/com/shop/shared/OrderMapper.java"}, ` +
	`{"path": "src/main/java/com/shop/order/OrderService.java", "role": "edit"}], ` +
	`"callers": ["com.shop.order.OrderService -> com.shop.order.OrderMapper"], "named_interfaces": [], ` +
	`"tests_reaching": ["com.shop.order.OrderServiceTest"]}, ` +
	`"expected_output": {"tests": ["com.shop.order.OrderServiceTest"], "modularity_tests": true}}.`

// planningTask is the first message of a planning: the user's task, the
// roles the manager can plan with, and their limits.
func planningTask(task UserTask, roles map[string]agents.Role, policy orchestration.Policy) string {
	var text strings.Builder
	text.WriteString("User task: " + task.Description + "\n\nWorker roles you can give tasks to:")
	var names []string
	for name := range roles {
		names = append(names, name)
	}
	sort.Strings(names)
	for _, name := range names {
		role := roles[name]
		budget, found := policy.Budgets[name]
		if !found {
			budget = policy.DefaultBudget
		}
		var capabilities []string
		for _, capability := range role.Capabilities {
			capabilities = append(capabilities, string(capability))
		}
		fmt.Fprintf(&text, "\n- %s: %s Tools: %s. At most %d model calls per task.",
			name, role.Description, strings.Join(capabilities, ", "), budget.MaxSteps)
	}
	return text.String()
}

// repairTask is the first message of a repair planning: the user's task,
// the plan that ran, and how each of its tasks ended.
func repairTask(task UserTask, roles map[string]agents.Role, policy orchestration.Policy, run orchestration.Run, repairsLeft int) string {
	var text strings.Builder
	text.WriteString(planningTask(task, roles, policy))
	text.WriteString("\n\nThe team worked on this task, and it is not done yet. What happened:")
	for _, taskRun := range run.Tasks {
		goal := ""
		for _, planned := range run.Plan.Tasks {
			if planned.ID == taskRun.ID {
				goal = planned.Goal
			}
		}
		fmt.Fprintf(&text, "\n- %s (%s) %s: %s", taskRun.ID, taskRun.Role, taskRun.State, goal)
		if taskRun.Reason != "" {
			fmt.Fprintf(&text, "\n  Why: %s", taskRun.Reason)
		}
		if taskRun.Outcome != nil && taskRun.Outcome.Result != nil {
			fmt.Fprintf(&text, "\n  Result: %s", taskRun.Outcome.Result)
		}
	}
	fmt.Fprintf(&text, "\n\nPlan the tasks that repair this: start from the current state of the repository, which keeps the changes "+
		"that were made. You can plan %d more repair(s) after this one. If the task cannot be done, plan no tasks and list why in "+
		"unresolved_questions.", repairsLeft)
	return text.String()
}

// Prompts returns the manager's texts for PROMPTS.md and the prompt hash:
// the instructions, the decision policy, the arbiter's message, the
// planning message of each mode (the roles' tools differ) and the repair
// message, rendered for placeholders, and the plan schema.
func Prompts() []agents.Prompt {
	prompts := []agents.Prompt{
		{Name: "manager/instructions", Text: instructions},
		{Name: "manager/decision-policy", Text: decisionPolicy},
		{Name: "manager/arbiter", Text: arbiterMessage([]string{"<question 1>", "<question 2>"}, agents.Budget{MaxSteps: 10})},
		{Name: "manager/questions-received", Text: questionsReceivedText},
	}
	policy := orchestration.DefaultPolicy
	task := UserTask{Description: "<user task>"}
	for _, mode := range []Mode{ModeBaseline, ModeManagerIntelligence, ModeRepositoryIntelligence} {
		roles := map[string]agents.Role{}
		for _, role := range RolesFor(mode, false, agents.Coder, agents.Tester) {
			roles[role.Name] = role
		}
		prompts = append(prompts, agents.Prompt{Name: "manager/planning-" + string(mode), Text: planningTask(task, roles, policy)})
		if mode == ModeBaseline {
			run := orchestration.Run{
				Plan:  orchestration.ExecutionPlan{Tasks: []orchestration.PlannedTask{{ID: "T1", Role: "coder", Goal: "<goal>"}}},
				Tasks: []orchestration.TaskRun{{ID: "T1", Role: "coder", State: orchestration.TaskFailed, Reason: "<reason>"}},
			}
			prompts = append(prompts, agents.Prompt{Name: "manager/repair", Text: repairTask(task, roles, policy, run, 0)})
		}
	}
	gated := map[string]agents.Role{}
	for _, role := range RolesFor(ModeManagerIntelligence, true, agents.Coder, agents.Tester) {
		gated[role.Name] = role
	}
	prompts = append(prompts, agents.Prompt{Name: "manager/planning-ri_manager+gate", Text: planningTask(task, gated, policy)})
	schema, _ := json.Marshal(planSchema([]string{"coder", "tester"}))
	return append(prompts, agents.Prompt{Name: "manager/plan-schema", Text: string(schema)})
}
