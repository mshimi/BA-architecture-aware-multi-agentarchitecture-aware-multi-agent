package orchestration

import (
	"time"

	"multi_agent/internal/agents"
)

// Policy holds the limits of a run (blueprint §27). The orchestrator sets
// them; the manager's plan only says what should happen.
type Policy struct {
	// Budgets are the budgets of each role, by role name; a role without
	// one gets DefaultBudget.
	Budgets       map[string]agents.Budget
	DefaultBudget agents.Budget

	// MaxRunTokens limits the new input and output tokens (llm.Usage.Counted)
	// of all tasks of a run together; 0 means no limit. A task gets at most what is left; when nothing is
	// left, the remaining tasks are skipped.
	MaxRunTokens int

	// MaxParallel is how many read-only tasks may run at the same time.
	// Tasks of roles that change files or run builds always run alone: they
	// share the project folder.
	MaxParallel int

	// Retries is how often a task is started again when the model could
	// not be reached. Other endings (out of steps, refused) are not retried:
	// the same task would cost the same again. (Guard G9.)
	Retries int

	// FixedTeam: a plan has exactly one task of the coder role and one of
	// the tester role, which depends on it (guard G1). The team's structure
	// is a controlled variable of the experiment: one manager, one coder,
	// one tester in every run, so that the costs per role can be compared.
	FixedTeam bool

	// CoderRole and TesterRole name the two roles of the fixed team; empty
	// means agents.Coder and agents.Tester.
	CoderRole  string
	TesterRole string
}

// DefaultPolicy is a starting point for a run on a real project: enough
// steps for a coder to read, change, build and test. The step limit is the
// real limit; the token limits (new input and output) are a safety net
// well above what the pilot runs used (a coder at most 43,000, a tester
// 25,000).
var DefaultPolicy = Policy{
	Budgets: map[string]agents.Budget{
		agents.Coder.Name:  {MaxSteps: 40, MaxTokens: 150_000, Timeout: 30 * time.Minute},
		agents.Tester.Name: {MaxSteps: 25, MaxTokens: 100_000, Timeout: 30 * time.Minute},
	},
	DefaultBudget: agents.Budget{MaxSteps: 20, MaxTokens: 100_000, Timeout: 20 * time.Minute},
	MaxRunTokens:  500_000,
	MaxParallel:   2,
	Retries:       1,
	FixedTeam:     true,
	CoderRole:     agents.Coder.Name,
	TesterRole:    agents.Tester.Name,
}

// Team returns the names of the fixed team's roles (see FixedTeam), with
// the defaults for empty ones.
func (p Policy) Team() (coder, tester string) {
	coder, tester = p.CoderRole, p.TesterRole
	if coder == "" {
		coder = agents.Coder.Name
	}
	if tester == "" {
		tester = agents.Tester.Name
	}
	return coder, tester
}

// budgetFor is the budget of a task of a role, limited to the tokens the
// run has left.
func (p Policy) budgetFor(role string, runTokensUsed int) agents.Budget {
	budget, found := p.Budgets[role]
	if !found {
		budget = p.DefaultBudget
	}
	if p.MaxRunTokens > 0 {
		left := p.MaxRunTokens - runTokensUsed
		if budget.MaxTokens == 0 || budget.MaxTokens > left {
			budget.MaxTokens = left
		}
	}
	return budget
}
