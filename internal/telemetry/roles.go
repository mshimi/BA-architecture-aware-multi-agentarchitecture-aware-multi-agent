package telemetry

import (
	"fmt"
	"slices"
	"strings"

	"multi_agent/internal/agents"
	"multi_agent/internal/manager"
	"multi_agent/internal/orchestration"
)

// Weights are what one token of each kind costs, relative to one new input
// token.
type Weights struct {
	NewInput float64 // input not read from the cache (cache writes included)
	Cached   float64 // input read from the cache
	Output   float64
}

// CostWeights are the weights of the thesis's cost-weighted tokens:
// Anthropic's price ratios of October 2026 (a cache read costs a tenth of
// an input token, an output token five times one). Cache writes count as
// new input; their 1.25 factor is left out, as in every table of the
// thesis. The role tables use these and nothing else hard-codes them.
var CostWeights = Weights{NewInput: 1, Cached: 0.1, Output: 5}

// weighted is the cost-weighted size of some tokens.
func weighted(tokens Tokens) float64 {
	return float64(tokens.Input-tokens.Cached)*CostWeights.NewInput +
		float64(tokens.Cached)*CostWeights.Cached + float64(tokens.Output)*CostWeights.Output
}

// RoleSummary is what one role cost in one condition (FF3 of the
// experiment plan): where the tokens go, per role.
type RoleSummary struct {
	Condition   string
	Role        string
	Runs        int // runs in which the role worked
	Agents      int // its plannings or tasks, repairs and arbitrations included
	ModelCalls  int
	ToolCalls   int
	FailedTasks int     // tasks that did not end succeeded (workers) or finished (manager)
	Tokens      int     // all tokens, cached input included: the cost of re-sending the conversation
	Weighted    float64 // cost-weighted tokens (CostWeights)
}

// SummarizeRoles sums up the agents of the records per condition and role:
// the manager, the coder and the tester, then other roles. With
// successfulOnly, only successful runs count.
func SummarizeRoles(records []TaskRecord, successfulOnly bool) []RoleSummary {
	var list []RoleSummary
	for _, condition := range Summarize(records) {
		byRole := map[string]*RoleSummary{}
		var roles []string
		for _, record := range records {
			if conditionOf(record) != condition.Mode || (successfulOnly && !record.Success) {
				continue
			}
			inRun := map[string]bool{}
			for _, agent := range record.Agents {
				summary, found := byRole[agent.Role]
				if !found {
					summary = &RoleSummary{Condition: condition.Mode, Role: agent.Role}
					byRole[agent.Role] = summary
					roles = append(roles, agent.Role)
				}
				if !inRun[agent.Role] {
					summary.Runs++
					inRun[agent.Role] = true
				}
				summary.Agents++
				summary.ModelCalls += agent.Steps
				summary.ToolCalls += agent.Exploration.ToolCalls
				summary.Tokens += agent.Tokens.Total
				summary.Weighted += weighted(agent.Tokens)
				if agent.State != string(orchestration.TaskSucceeded) && agent.State != string(agents.StatusFinished) {
					summary.FailedTasks++
				}
			}
		}
		for _, role := range roleOrder(roles) {
			list = append(list, *byRole[role])
		}
	}
	return list
}

// roleOrder puts the team's roles first: manager, coder, tester.
func roleOrder(roles []string) []string {
	team := []string{manager.RoleName, agents.Coder.Name, agents.Tester.Name}
	var ordered []string
	for _, known := range team {
		for _, role := range roles {
			if role == known {
				ordered = append(ordered, role)
			}
		}
	}
	for _, role := range roles {
		if !slices.Contains(team, role) {
			ordered = append(ordered, role)
		}
	}
	return ordered
}

// RoleMarkdown writes the role summaries as a table; the shares are of
// the condition's total.
func RoleMarkdown(summaries []RoleSummary) string {
	totals := map[string]int{}
	weightedTotals := map[string]float64{}
	for _, summary := range summaries {
		totals[summary.Condition] += summary.Tokens
		weightedTotals[summary.Condition] += summary.Weighted
	}
	var text strings.Builder
	text.WriteString("| Condition | Role | Runs | Model calls | Tool calls | Tokens (total) | Share | Tokens (weighted) | Share | Failed tasks |\n")
	text.WriteString("|---|---|---:|---:|---:|---:|---:|---:|---:|---:|\n")
	for _, summary := range summaries {
		fmt.Fprintf(&text, "| %s | %s | %d | %d | %d | %d | %s | %.0f | %s | %d |\n", summary.Condition, summary.Role, summary.Runs,
			summary.ModelCalls, summary.ToolCalls, summary.Tokens, share(float64(summary.Tokens), float64(totals[summary.Condition])),
			summary.Weighted, share(summary.Weighted, weightedTotals[summary.Condition]), summary.FailedTasks)
	}
	return text.String()
}

func share(part, total float64) string {
	if total == 0 {
		return "–"
	}
	return fmt.Sprintf("%.0f %%", 100*part/total)
}
