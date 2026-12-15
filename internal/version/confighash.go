package version

import (
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
)

// Settings is everything that changes how a run behaves besides the
// prompts. cmd fills it from the run's actual policy and manager settings
// and from the program's constants, in these plain types, so that the hash
// names what the run was made with and this package needs none of the
// layers it describes.
//
// The condition of a run is not part of it: the mode, the gate and the
// efforts per role differ between the conditions of one series, so they
// are recorded in the telemetry's Setup, and CheckSeries compares them
// within a condition.
type Settings struct {
	// The orchestrator's policy.
	Budgets       map[string]Budget // per role
	DefaultBudget Budget
	MaxRunTokens  int
	MaxParallel   int
	Retries       int
	FixedTeam     bool
	Team          []string // the fixed team's roles: the coder, then the tester

	// The manager's settings.
	ManagerBudget    Budget
	MaxRepairs       int
	ArbiterAllowance Budget

	// The program's constants.
	DefaultMaxSteps int
	ToolLimits      map[string]ToolLimit // per tool
	StepMaxBytes    int
	MaxTestRuns     int // the coder's limit of test runs per task (guard G10)
	MaxAnswer       int
}

// Budget is the budget of one role or planning.
type Budget struct {
	MaxSteps       int
	MaxTokens      int
	TimeoutSeconds float64
}

// ToolLimit is the limit of one tool's results.
type ToolLimit struct {
	MaxBytes int
	KeepTail bool // the end of a long result is kept instead of the start
	Notice   string
}

// ConfigHash is the SHA-256 of the settings, as hex.
func ConfigHash(settings Settings) string {
	// encoding/json writes map keys sorted, so the bytes are stable.
	data, _ := json.Marshal(settings)
	sum := sha256.Sum256(data)
	return hex.EncodeToString(sum[:])
}
