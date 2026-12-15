package manager

import (
	"context"
	"encoding/json"
	"fmt"
	"path/filepath"
	"slices"
	"strings"
	"time"

	"multi_agent/internal/agents"
	"multi_agent/internal/orchestration"
	"multi_agent/internal/tools"
)

// RoleName is the name of the manager's role: in its tasks, its budgets
// and efforts, and the prepared context with the ri_ questions.
const RoleName = "manager"

// Runner runs one agent task; *agents.Runtime is the real one. The
// manager plans with the same loop as the workers, with its own role. It
// has the same method as orchestration.Worker: each layer declares the port
// it needs, and the one runtime satisfies both.
type Runner interface {
	Run(ctx context.Context, task agents.Task) agents.Outcome
}

// Executor runs a plan; *orchestration.Orchestrator is the real one.
type Executor interface {
	Run(ctx context.Context, plan orchestration.ExecutionPlan) (orchestration.Run, error)
	Roles() map[string]agents.Role
	Policy() orchestration.Policy
	PreparesContext() bool
}

// Config holds the manager's settings.
type Config struct {
	Mode       Mode
	Budget     agents.Budget // the limits of one planning
	MaxRepairs int           // how often the manager plans again after a run that did not succeed

	// Context prepares the facts about the repository for the manager's
	// planning, from the user's task. nil in the baseline.
	Context agents.ContextProvider

	// OwnFiles lists the files the team created in the repository (new,
	// not committed), so that a failing test the team wrote itself is told
	// from a failure in an existing test: only the latter is a production
	// failure that starts a repair. nil: every failure counts.
	OwnFiles func(ctx context.Context) []string

	// Project is the repository the plan's paths and test names are checked
	// against when the manager hands in its plan. nil: the paths are not
	// looked up.
	Project Project

	// ArchitectureTests are the project's architecture test classes, e.g.
	// "ModularityTests". A plan may name them by their simple name; they
	// are folded into expected_output.modularity_tests.
	ArchitectureTests []string

	// Gate is the gate condition (ri_manager only): the coder has the
	// architecture check, and the engine checks after every write.
	Gate bool

	// ArbiterAllowance is what the planning after the arbiter's answer gets
	// on top of what is left of the first planning's budget: not a fresh
	// budget, the manager's caution is a real cost of the run.
	ArbiterAllowance agents.Budget
}

// DefaultConfig plans with the Repository Intelligence and repairs once.
var DefaultConfig = Config{
	Mode:             ModeRepositoryIntelligence,
	Budget:           agents.Budget{MaxSteps: 25, MaxTokens: 100_000, Timeout: 15 * time.Minute},
	MaxRepairs:       1,
	ArbiterAllowance: agents.Budget{MaxSteps: 5, MaxTokens: 20_000, Timeout: 5 * time.Minute},
}

// TeamManager plans a user task, hands the plan to the orchestrator, and
// evaluates the results (blueprint §21–25, §45).
type TeamManager struct {
	runner   Runner
	executor Executor
	config   Config

	// OnPlan is called with every plan before it runs, e.g. to show it.
	// Optional.
	OnPlan func(plan PlanResponse)
}

// New creates the team manager.
func New(runner Runner, executor Executor, config Config) *TeamManager {
	return &TeamManager{runner: runner, executor: executor, config: config}
}

// RolesFor returns the worker roles for a mode: without the Repository
// Intelligence unless the workers use it in that mode (the baseline and
// ri_manager). The architecture check (ri_violations) goes with it, except
// for the coder of the gate condition (gate), who keeps that one tool. The
// orchestrator gets these roles.
func RolesFor(mode Mode, gate bool, roles ...agents.Role) []agents.Role {
	var result []agents.Role
	for _, role := range roles {
		if !workersUseIntelligence(mode) {
			role = role.Without(tools.CapabilityRepositoryIntelligence)
			if !gate || role.Name != agents.Coder.Name {
				role = role.Without(tools.CapabilityArchitecture)
			}
		}
		result = append(result, role)
	}
	return result
}

// Handle does a user task: plan, run, evaluate, and repair up to
// MaxRepairs times when the run did not succeed or a test failed.
func (m *TeamManager) Handle(ctx context.Context, task UserTask) Report {
	report := Report{Task: task, Mode: m.config.Mode, Gate: m.config.Gate}
	if problem := m.checkMode(); problem != "" {
		report.Status, report.Problem = StatusFailed, problem
		return report
	}
	goal := planningTask(task, m.executor.Roles(), m.executor.Policy())

	for repair := 0; ; repair++ {
		plan, problem := m.plan(ctx, &report, goal, repair)
		if problem != "" {
			report.Status, report.Problem = StatusFailed, problem
			return report
		}
		if len(plan.Tasks) == 0 && repair > 0 {
			// A repair manager has the test output; a fixed policy adds nothing.
			report.Status, report.Problem = StatusFailed, "the manager could not plan a repair: "+strings.Join(plan.UnresolvedQuestions, "; ")
			return report
		}
		if len(plan.Tasks) == 0 {
			// The escalation branch: the arbiter answers once, in the same
			// conversation; asking again ends the run.
			report.Questions = append(report.Questions, QuestionRound{Round: 1, Questions: plan.UnresolvedQuestions})
			plan, problem = m.arbitrate(ctx, &report, report.Planning[len(report.Planning)-1], plan.UnresolvedQuestions)
			if problem != "" {
				report.Status, report.Problem = StatusFailed, problem
				return report
			}
			if len(plan.Tasks) == 0 {
				report.Questions = append(report.Questions, QuestionRound{Round: 2, Questions: plan.UnresolvedQuestions})
				report.Status, report.Problem = StatusEscalated, "the manager asked again after the arbiter's answer"
				return report
			}
		}
		if len(plan.UnresolvedQuestions) > 0 {
			report.OpenQuestions = append(report.OpenQuestions, plan.UnresolvedQuestions...)
		}
		if m.OnPlan != nil {
			m.OnPlan(plan)
		}

		run, err := m.executor.Run(ctx, plan.executionPlan())
		if run.ID != "" {
			report.Runs = append(report.Runs, run)
			report.Usage = report.Usage.Add(run.Usage)
		}
		var own []string
		if m.config.OwnFiles != nil && run.ID != "" {
			own = m.config.OwnFiles(ctx)
		}
		done, ignored := succeeded(run, own)
		report.OwnTestFailures = append(report.OwnTestFailures, ignored...)
		switch {
		case run.ID == "":
			report.Status, report.Problem = StatusFailed, "the plan could not run: "+err.Error()
			return report
		case done:
			report.Status = StatusDone
			return report
		case ctx.Err() != nil:
			report.Status, report.Problem = StatusFailed, "the task was cancelled"
			return report
		case repair == m.config.MaxRepairs:
			report.Status, report.Problem = StatusFailed, fmt.Sprintf("not done after %d repair(s): %s", repair, failures(run))
			return report
		}
		goal = repairTask(task, m.executor.Roles(), m.executor.Policy(), run, m.config.MaxRepairs-repair-1)
	}
}

// plan lets the manager plan: it explores the repository with its tools
// and hands in a plan, which its role checks before accepting it.
func (m *TeamManager) plan(ctx context.Context, report *Report, goal string, repair int) (PlanResponse, string) {
	id := "plan"
	if repair > 0 {
		id = fmt.Sprintf("repair-%d", repair)
	}
	task := agents.Task{ID: id, Role: m.role(), Goal: goal, Budget: m.config.Budget}
	if m.config.Context != nil {
		prepared := m.config.Context.Prepare(ctx, RoleName, report.Task.Description)
		task.Context = prepared.Text
		report.Prepared = append(report.Prepared, prepared)
	}
	outcome := m.runner.Run(ctx, task)
	report.Planning = append(report.Planning, outcome)
	report.Usage = report.Usage.Add(outcome.Usage)
	return m.readPlan(report, outcome)
}

// arbitrate gives the manager the arbiter's answer to its questions, in
// the conversation of its planning (the exploration stays), and lets it
// plan again with what is left of its budget plus the allowance.
func (m *TeamManager) arbitrate(ctx context.Context, report *Report, first agents.Outcome, questions []string) (PlanResponse, string) {
	allowance := m.config.ArbiterAllowance
	budget := agents.Budget{
		MaxSteps: max(m.config.Budget.MaxSteps-first.Steps, 0) + allowance.MaxSteps,
		Timeout:  allowance.Timeout,
	}
	if m.config.Budget.MaxTokens > 0 {
		budget.MaxTokens = max(m.config.Budget.MaxTokens-first.Usage.Counted(), 0) + allowance.MaxTokens
	}
	task := agents.Task{ID: "plan-arbiter", Role: m.role(), Goal: arbiterMessage(questions, budget),
		Continue: agents.ResultAnswered(first.Messages, questionsReceivedText), Budget: budget}
	outcome := m.runner.Run(ctx, task)
	report.Arbitrated = true
	report.Arbitration = &outcome
	report.Usage = report.Usage.Add(outcome.Usage)
	return m.readPlan(report, outcome)
}

// readPlan reads the plan a planning handed in, or says why there is none.
func (m *TeamManager) readPlan(report *Report, outcome agents.Outcome) (PlanResponse, string) {
	if outcome.Status != agents.StatusFinished {
		problem := fmt.Sprintf("the manager could not plan: it ended with %s after %d steps", outcome.Status, outcome.Steps)
		if outcome.Error != "" {
			problem += ": " + outcome.Error
		}
		return PlanResponse{}, problem
	}
	var plan PlanResponse
	if err := json.Unmarshal(outcome.Result, &plan); err != nil {
		return PlanResponse{}, "the manager's plan cannot be read: " + err.Error()
	}
	plan = plan.normalized(m.config.ArchitectureTests)
	report.Plans = append(report.Plans, plan)
	return plan, ""
}

// role is the manager's role: it reads the repository (and asks the
// Repository Intelligence, unless in the baseline) but never changes it.
func (m *TeamManager) role() agents.Role {
	known := map[string]bool{}
	var names []string
	for name := range m.executor.Roles() {
		known[name] = true
		names = append(names, name)
	}
	role := agents.Role{
		Name:         RoleName,
		Instructions: instructions,
		Capabilities: []tools.Capability{tools.CapabilityRead, tools.CapabilityRepositoryIntelligence, tools.CapabilityArchitecture},
		Result:       planSchema(names),
		Check:        checkPlan(known, m.config.Project, m.config.ArchitectureTests, m.executor.Policy()),
	}
	if m.config.Mode == ModeBaseline {
		role = role.Without(tools.CapabilityRepositoryIntelligence).Without(tools.CapabilityArchitecture)
	}
	return role
}

// checkMode makes sure the team has the tools and contexts of the mode, or
// the conditions of the experiment would mix: in the baseline nobody asks
// the Repository Intelligence or gets a prepared context; in ri_manager
// only the manager does, and with the gate the coder has the architecture
// check, nothing else of the RI.
func (m *TeamManager) checkMode() string {
	if m.config.Gate && m.config.Mode != ModeManagerIntelligence {
		return "the gate is a condition of ri_manager only"
	}
	switch m.config.Mode {
	case ModeBaseline:
		if m.config.Context != nil || m.executor.PreparesContext() {
			return "the baseline gets no prepared context; leave the context provider out"
		}
	case ModeManagerIntelligence:
		if m.executor.PreparesContext() {
			return "in ri_manager only the manager gets a prepared context; leave the orchestrator's context provider out"
		}
	case ModeRepositoryIntelligence:
		return ""
	default:
		return fmt.Sprintf("unknown mode %q", m.config.Mode)
	}
	for name, role := range m.executor.Roles() {
		if slices.Contains(role.Capabilities, tools.CapabilityRepositoryIntelligence) {
			return fmt.Sprintf("the worker role %s has the Repository Intelligence in mode %s; build the roles with RolesFor", name, m.config.Mode)
		}
		gateCoder := m.config.Gate && name == agents.Coder.Name
		if slices.Contains(role.Capabilities, tools.CapabilityArchitecture) && !gateCoder {
			return fmt.Sprintf("the worker role %s has the architecture check in mode %s without the gate; build the roles with RolesFor", name, m.config.Mode)
		}
	}
	return ""
}

// succeeded says whether a run did the work: every task succeeded, and no
// test report says an existing test failed. A failing test that lives in a
// file the team created itself (ownFiles) is not a production failure: it
// proves nothing about the change, so it is returned as ignored instead of
// starting a repair.
func succeeded(run orchestration.Run, ownFiles []string) (done bool, ignored []string) {
	if run.Status != orchestration.RunSucceeded {
		return false, nil
	}
	own := map[string]bool{}
	for _, file := range ownFiles {
		own[strings.TrimSuffix(filepath.Base(file), filepath.Ext(file))] = true
	}
	done = true
	for _, task := range run.Tasks {
		if task.Outcome == nil || agents.ResultStatus(task.Outcome.Result) != agents.ResultFailed {
			continue
		}
		failures := agents.ResultFailures(task.Outcome.Result)
		if len(failures) == 0 {
			done = false
			continue
		}
		for _, failure := range failures {
			if own[testClass(failure)] {
				ignored = append(ignored, failure)
			} else {
				done = false
			}
		}
	}
	return done, ignored
}

// testClass is the simple class name a tester's failure names:
// "com.shop.OrderTest#places: expected 2 but was 3" → OrderTest.
func testClass(failure string) string {
	name := failure
	if i := strings.IndexAny(name, "#: \t"); i >= 0 {
		name = name[:i]
	}
	if i := strings.LastIndex(name, "."); i >= 0 {
		name = name[i+1:]
	}
	return name
}

// failures names what did not succeed in a run, for the report.
func failures(run orchestration.Run) string {
	var list []string
	for _, task := range run.Tasks {
		switch {
		case task.State != orchestration.TaskSucceeded:
			list = append(list, fmt.Sprintf("%s %s (%s)", task.ID, task.State, task.Reason))
		case task.Outcome != nil && agents.ResultStatus(task.Outcome.Result) == agents.ResultFailed:
			list = append(list, fmt.Sprintf("%s reports failed tests", task.ID))
		}
	}
	return strings.Join(list, "; ")
}
