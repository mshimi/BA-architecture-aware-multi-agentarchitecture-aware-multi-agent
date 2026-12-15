package telemetry

import (
	"strings"
	"testing"
)

func TestCostWeightsAreTheThesisOnes(t *testing.T) {
	// A change of the weights changes every table of the thesis: it must be
	// deliberate and visible.
	if CostWeights != (Weights{NewInput: 1, Cached: 0.1, Output: 5}) {
		t.Errorf("weights: %+v", CostWeights)
	}
}

func TestRoleSummary(t *testing.T) {
	manager := AgentRecord{Role: "manager", State: "finished", Steps: 4, Tokens: Tokens{Input: 60_000, Cached: 10_000, Output: 2_000, Total: 62_000}}
	coder := AgentRecord{Role: "coder", State: "succeeded", Steps: 10, Tokens: Tokens{Input: 30_000, Cached: 20_000, Output: 3_000, Total: 33_000}}
	tester := AgentRecord{Role: "tester", State: "failed", Steps: 2, Tokens: Tokens{Input: 5_000, Output: 0, Total: 5_000}}
	records := []TaskRecord{
		{Mode: "baseline", Success: true, Agents: []AgentRecord{manager, coder, tester}},
		{Mode: "baseline", Success: false, Agents: []AgentRecord{manager}},
	}
	all := SummarizeRoles(records, false)
	if len(all) != 3 || all[0].Role != "manager" || all[0].Runs != 2 || all[0].Tokens != 124_000 || all[2].FailedTasks != 1 {
		t.Fatalf("all runs: %+v", all)
	}
	// manager: (60k-10k)×1 + 10k×0.1 + 2k×5 = 61 000 per run.
	if all[0].Weighted != 122_000 || all[1].Weighted != 10_000+2_000+15_000 {
		t.Errorf("weighted: manager %.0f, coder %.0f", all[0].Weighted, all[1].Weighted)
	}
	successful := SummarizeRoles(records, true)
	if successful[0].Runs != 1 || successful[0].Tokens != 62_000 {
		t.Errorf("successful runs: %+v", successful[0])
	}
	// Shares of the successful runs: total 100 000 tokens; weighted 61 000 + 27 000 + 5 000 = 93 000.
	table := RoleMarkdown(successful)
	for _, want := range []string{
		"| baseline | manager | 1 | 4 | 0 | 62000 | 62 % | 61000 | 66 % | 0 |",
		"| baseline | coder | 1 | 10 | 0 | 33000 | 33 % | 27000 | 29 % | 0 |",
		"| baseline | tester | 1 | 2 | 0 | 5000 | 5 % | 5000 | 5 % | 1 |",
	} {
		if !strings.Contains(table, want) {
			t.Errorf("missing %q in:\n%s", want, table)
		}
	}
}
