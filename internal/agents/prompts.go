package agents

import (
	"encoding/json"

	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// sampleGateResult is the check the gate's sample lines are rendered from:
// one cyclic edge introduced, one cycle group now.
var sampleGateResult = tools.GateResult{
	Edges:  tools.GateDiff{Introduced: []string{"<module> → <module>"}},
	Groups: []string{"<cycle group>"},
}

// Prompt is one prompt template, by name, for PROMPTS.md and the prompt
// hash of every record (internal/version).
type Prompt struct {
	Name string
	Text string
}

// Prompts returns the texts the agent loop and the worker roles send to
// the model: the roles' descriptions, instructions and result schemas, the
// first message rendered for a sample coder and tester task, the budget
// notes and the loop's reminders. A change to any of them is a new
// harness version.
func Prompts() []Prompt {
	var prompts []Prompt
	for _, role := range []Role{Coder, Tester} {
		schema, _ := json.Marshal(role.Result)
		prompts = append(prompts,
			Prompt{Name: role.Name + "/description", Text: role.Description},
			Prompt{Name: role.Name + "/instructions", Text: role.Instructions},
			Prompt{Name: role.Name + "/result-schema", Text: string(schema)},
		)
	}
	sample := Task{
		Goal: "<goal>",
		Facts: Facts{
			Files:         []FileFact{{Path: "<path>", Role: FileMove, To: "<to>"}, {Path: "<path>", Role: FileEdit}},
			Callers:       []string{"<caller>"},
			TestsReaching: []string{"<test>"},
		},
		ExpectedOutput:    ExpectedOutput{Tests: []string{"<test>"}, ModularityTests: true},
		ArchitectureTests: []string{"ModularityTests"},
		Budget:            Budget{MaxTokens: 150_000},
	}
	coder, tester := sample, sample
	coder.Role, tester.Role = Coder, Tester
	limited := Budget{MaxTokens: 100}
	finish := finishDefinition(Coder)
	prompts = append(prompts,
		Prompt{Name: "agents/one-step-rule", Text: OneStepRule},
		Prompt{Name: "agents/first-message-coder", Text: firstMessage(coder, 40)},
		Prompt{Name: "agents/first-message-tester", Text: firstMessage(tester, 25)},
		Prompt{Name: "agents/budget-last-call", Text: budgetNote(Budget{}, 1, 0)},
		Prompt{Name: "agents/budget-few-calls", Text: budgetNote(Budget{}, warnSteps, 0)},
		Prompt{Name: "agents/budget-tokens", Text: budgetNote(limited, 10, 90)},
		Prompt{Name: "agents/reminder-cut", Text: cutReminder},
		Prompt{Name: "agents/reminder-finish", Text: finishReminder},
		Prompt{Name: "agents/finish-alone", Text: finishAlone},
		Prompt{Name: "agents/finish-tool", Text: finish.Description},
		Prompt{Name: "agents/gate-note", Text: gateNote},
		Prompt{Name: "agents/gate-introduced", Text: gateLine(sampleGateResult)},
		Prompt{Name: "agents/gate-none", Text: gateLine(tools.GateResult{})},
		Prompt{Name: "agents/gate-query", Text: queryLine(sampleGateResult)},
		Prompt{Name: "agents/withheld", Text: withheldNotice(llm.ToolCall{Name: "<tool>", Arguments: json.RawMessage(`{"<argument>":"<value>"}`)}, 4, 18*1024)},
	)
	return prompts
}
