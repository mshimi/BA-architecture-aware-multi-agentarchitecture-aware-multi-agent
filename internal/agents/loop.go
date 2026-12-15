package agents

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"strings"
	"time"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// finishTool is the tool a worker hands in its result with. It is not in
// the catalog: the loop handles it.
const finishTool = "finish"

// resultAccepted answers the finish call whose result was accepted (see
// ResultAnswered for a task that goes on after it).
const resultAccepted = "result accepted"

// DefaultMaxSteps limits a task whose budget names no step limit.
const DefaultMaxSteps = 30

// The loop's own words to the model (listed in PROMPTS.md).
const (
	cutReminder    = "Your answer was cut at the token limit. Answer shorter, or change the files in smaller steps."
	finishReminder = "You have not handed in your result. Call finish with it; if you cannot go on, say why in the result."
	finishAlone    = "call finish alone, after you have seen the results of your other tool calls"
)

// Step is one model call of a task, for progress output, telemetry and
// traces.
type Step struct {
	Number     int
	StopReason llm.StopReason
	Usage      llm.Usage
	Text       string
	ToolCalls  []llm.ToolCall
	Started    time.Time     // when the model call was sent
	Duration   time.Duration // how long the model took to answer
}

// Run lets a worker do a task (blueprint §28): the model reads the task,
// calls tools, sees their results, and goes on until it hands in its
// result with finish or the budget is used up. Every tool call goes
// through the catalog with the role's capabilities, so a role can only use
// its own tools.
func (r *Runtime) Run(ctx context.Context, task Task) Outcome {
	start := time.Now()
	if task.Budget.Timeout > 0 {
		var cancel context.CancelFunc
		ctx, cancel = context.WithTimeout(ctx, task.Budget.Timeout)
		defer cancel()
	}
	maxSteps := task.Budget.MaxSteps
	if maxSteps <= 0 {
		maxSteps = DefaultMaxSteps
	}

	ctx = llm.WithTask(ctx, task.ID) // a raw exchange of the model call names its task

	ctx = tools.WithCall(ctx, callInfo(task)) // the tools learn who calls them and which guards apply

	outcome := Outcome{TaskID: task.ID, ToolCalls: map[string]int{}}
	stats := tools.NewStats() // this task's tool calls only
	request := llm.Request{
		System:   task.Role.Instructions,
		Tools:    append(r.withGateNote(task.Role, LLMTools(r.tools.Definitions(task.Role.Capabilities...))), finishDefinition(task.Role)),
		Messages: []llm.Message{{Role: llm.RoleUser, Text: firstMessage(task, maxSteps)}},
	}
	if len(task.Continue) > 0 {
		request.Messages = continued(task.Continue, task.Goal)
	}
	// The role's effort goes with every request of the task (an empty one
	// is the client's).
	request.Effort = r.Efforts[task.Role.Name]
	outcome.Effort = request.Effort
	if outcome.Effort == "" {
		outcome.Effort = r.ClientEffort
	}
	if r.Tracer != nil {
		r.Tracer.TaskStarted(task, request)
	}
	end := func(status Status) Outcome {
		outcome.Status = status
		outcome.Duration = time.Since(start)
		outcome.Tools = stats.Snapshot()
		outcome.Messages = request.Messages
		if r.Tracer != nil {
			r.Tracer.TaskEnded(task.ID, outcome)
		}
		return outcome
	}

	for outcome.Steps < maxSteps {
		called := time.Now()
		response, err := r.llm.Complete(ctx, request)
		if err != nil {
			if errors.Is(ctx.Err(), context.DeadlineExceeded) {
				return end(StatusTimeout)
			}
			outcome.Error = err.Error()
			return end(StatusFailed)
		}
		outcome.Steps++
		outcome.Usage = outcome.Usage.Add(response.Usage)
		outcome.CallUsage = append(outcome.CallUsage, response.Usage)
		message := response.Message
		if message.Text == "" && len(message.ToolCalls) == 0 {
			message.Text = "(no answer)" // an empty message would be refused by the provider
		}
		request.Messages = append(request.Messages, message)
		step := Step{Number: outcome.Steps, StopReason: response.StopReason, Usage: response.Usage, Text: message.Text,
			ToolCalls: message.ToolCalls, Started: called, Duration: time.Since(called)}
		if r.OnStep != nil {
			r.OnStep(task.ID, step)
		}
		if r.Tracer != nil {
			r.Tracer.ModelCalled(task.ID, step)
		}
		if response.StopReason == llm.StopRefusal {
			return end(StatusRefused)
		}

		// The answer to the model: the results of its tool calls, or a
		// reminder to hand in its result.
		answer := llm.Message{Role: llm.RoleUser}
		switch {
		case len(message.ToolCalls) > 0:
			var result json.RawMessage
			answer, result = r.runCalls(ctx, task, message.ToolCalls, &outcome, stats)
			if result != nil {
				request.Messages = append(request.Messages, answer)
				outcome.Result = result
				return end(StatusFinished)
			}
		case response.StopReason == llm.StopMaxTokens:
			answer.Text = cutReminder
		default:
			answer.Text = finishReminder
		}
		if errors.Is(ctx.Err(), context.DeadlineExceeded) {
			return end(StatusTimeout)
		}
		used := outcome.Usage.Counted()
		if task.Budget.MaxTokens > 0 && used >= task.Budget.MaxTokens {
			return end(StatusOutOfTokens)
		}
		if note := budgetNote(task.Budget, maxSteps-outcome.Steps, used); note != "" {
			answer.Text = strings.TrimSpace(answer.Text + "\n\n" + note)
		}
		request.Messages = append(request.Messages, answer)
	}
	return end(StatusOutOfSteps)
}

// runCalls runs the model's tool calls in order and answers each one. A
// finish call alone with a valid result ends the task: its arguments are
// returned as the result. A step of finish calls only counts as finish
// alone: they are checked in order, the first valid one ends the task and
// the rest are not looked at (a model sometimes sends its result and an
// empty finish together). The calls belong to the outcome's last model
// call; their counts, refused finish calls and architecture checks go into
// the outcome.
func (r *Runtime) runCalls(ctx context.Context, task Task, calls []llm.ToolCall, outcome *Outcome, stats *tools.Stats) (llm.Message, json.RawMessage) {
	role := task.Role
	step := outcome.Steps
	answer := llm.Message{Role: llm.RoleUser}
	var result json.RawMessage
	sizes := stepResults{}
	onlyFinish := true
	for _, call := range calls {
		onlyFinish = onlyFinish && call.Name == finishTool
	}
	for number, call := range calls {
		started := time.Now()
		outcome.ToolCalls[call.Name]++
		var content string
		var isError bool
		var classes []tools.TestClass
		var checks []ArchitectureCheck // the checks of this call, for the outcome and the tracer
		switch {
		case call.Name != finishTool:
			toolResult := r.tools.Call(ctx, call.Name, call.Arguments, role.Capabilities...)
			classes = toolResult.Classes
			capability, _ := r.tools.Capability(call.Name)
			if check, line, ok := r.architectureCheck(ctx, task, step, call.Name, capability, toolResult); ok {
				checks = append(checks, check)
				toolResult.Content = strings.TrimRight(toolResult.Content, "\n") + "\n" + line
			}
			if check, ok := testsCheck(task, step, call.Name, toolResult); ok {
				checks = append(checks, check)
			}
			if sizes.withhold(capability, len(toolResult.Content), toolResult.IsError) {
				toolResult = tools.Result{Content: withheldNotice(call, number+1, len(toolResult.Content))}
				stats.RecordWithheld(call.Name)
			}
			stats.Record(call.Name, capability, toolResult)
			content, isError = toolResult.Content, toolResult.IsError
		case len(calls) > 1 && !onlyFinish:
			content, isError = finishAlone, true
		case result != nil:
			content = "ignored: a result was accepted already"
		default:
			// A call partly written as text is repaired when the repaired call
			// is valid; otherwise the model gets the original problem.
			arguments := call.Arguments
			message := tools.Validate(role.Result, arguments)
			if message != "" {
				if repaired, changed := tools.RecoverMarkup(arguments); changed && tools.Validate(role.Result, repaired) == "" {
					arguments, message = repaired, ""
				}
			}
			if message == "" && role.Check != nil {
				message = role.Check(arguments)
			}
			if message != "" {
				content, isError = "the result is not valid: "+message+". Call finish again with a corrected result.", true
				outcome.FinishRefusals++
			} else {
				content, result = resultAccepted, arguments
			}
		}
		toolResult := llm.ToolResult{CallID: call.ID, Content: content, IsError: isError}
		answer.ToolResults = append(answer.ToolResults, toolResult)
		if r.Tracer != nil {
			r.Tracer.ToolCalled(task.ID, step, call, toolResult, classes, time.Since(started))
		}
		for _, check := range checks {
			outcome.ArchitectureChecks = append(outcome.ArchitectureChecks, check)
			if r.Tracer != nil {
				r.Tracer.ArchitectureChecked(task.ID, role.Name, check)
			}
		}
	}
	return answer, result
}

// stepResults keeps the size of the tool results one model step has
// returned so far, for the step's limit (tools.StepMaxBytes).
type stepResults struct {
	bytes       int
	results     int
	withholding bool
}

// withhold says whether a result of the given size is withheld, and counts
// it when it is not. Results of read and Repository Intelligence tools are
// withheld once the step is full: they can be asked for again in the next
// step at no other cost. From the first withheld result on, every later
// one of them in the step is withheld too, so the step keeps the order of
// the calls. The first result of a step is never withheld, and neither are
// results of write and execute tools: those tools have changed files or run
// the build already, and the model must see what happened.
//
// An error result is never withheld either: it is a line or two, and
// withholding it would make the model repeat the failed call a step later.
func (s *stepResults) withhold(capability tools.Capability, size int, isError bool) bool {
	rereadable := capability == tools.CapabilityRead || capability == tools.CapabilityRepositoryIntelligence ||
		capability == tools.CapabilityArchitecture
	if rereadable && !isError && s.results > 0 && (s.withholding || s.bytes+size > tools.StepMaxBytes) {
		s.withholding = true
		return true
	}
	s.bytes += size
	s.results++
	return false
}

// maxNoticeArguments is how much of a call's arguments the withheld notice
// shows, so the model can ask for exactly that call again.
const maxNoticeArguments = 80

// withheldNotice replaces a withheld result: which call it was, how big,
// and what to do.
func withheldNotice(call llm.ToolCall, number, size int) string {
	arguments := strings.Join(strings.Fields(string(call.Arguments)), " ")
	if len(arguments) > maxNoticeArguments {
		arguments = arguments[:maxNoticeArguments] + "..."
	}
	return fmt.Sprintf("result of %s (call %d, %s) withheld, %d KB: the step's results are full; ask for it in its own step",
		call.Name, number, arguments, (size+1023)/1024)
}

// finishDefinition is the finish tool of a role: its arguments are the
// role's result.
func finishDefinition(role Role) llm.Tool {
	return llm.Tool{
		Name: finishTool,
		Description: "Hands in your result and ends the task. Call it alone, when the task is done or when you cannot go on; " +
			"the arguments are your result.",
		InputSchema: role.Result,
	}
}

// firstMessage tells the worker its task, the plan's facts, the prepared
// facts, and its budget.
func firstMessage(task Task, maxSteps int) string {
	var text strings.Builder
	text.WriteString("Task: " + task.Goal + "\n")
	if facts := factsText(task); facts != "" {
		text.WriteString("\n" + facts)
	}
	if task.Context != "" {
		text.WriteString("\nFacts about the repository prepared for this task:\n" + task.Context + "\n")
	}
	fmt.Fprintf(&text, "\nBudget: at most %d model calls", maxSteps)
	if task.Budget.MaxTokens > 0 {
		fmt.Fprintf(&text, " and %d new input and output tokens", task.Budget.MaxTokens)
	}
	text.WriteString(". Hand in your result with the finish tool.")
	return text.String()
}

// continued is an earlier conversation with the next words of the user:
// the text is added to the last message when that is the user's (it holds
// the result of the finish call, which every tool call needs an answer
// to), otherwise it is a new message. The earlier messages are copied, so
// the earlier outcome keeps its own.
func continued(messages []llm.Message, text string) []llm.Message {
	result := append([]llm.Message(nil), messages...)
	last := len(result) - 1
	if result[last].Role != llm.RoleUser {
		return append(result, llm.Message{Role: llm.RoleUser, Text: text})
	}
	if result[last].Text == "" {
		result[last].Text = text
	} else {
		result[last].Text += "\n\n" + text
	}
	return result
}

// warnSteps is how many model calls before the step limit the worker is
// warned.
const warnSteps = 3

// budgetNote warns the worker when its budget is nearly used up, so it
// hands in what it has instead of being stopped without a result. In the
// pilot, coders were stopped right after their work was done, while they
// were still checking it.
func budgetNote(budget Budget, stepsLeft, tokensUsed int) string {
	finishNow := "If the work is done, call finish now with your result."
	switch {
	case stepsLeft == 1:
		return "Budget: this is your last model call. Call finish now with what you have, and say what is not done."
	case stepsLeft <= warnSteps:
		return fmt.Sprintf("Budget: %d model calls are left. %s", stepsLeft, finishNow)
	case budget.MaxTokens > 0 && tokensUsed >= budget.MaxTokens*8/10:
		return fmt.Sprintf("Budget: %d of %d new input and output tokens are used. %s", tokensUsed, budget.MaxTokens, finishNow)
	}
	return ""
}
