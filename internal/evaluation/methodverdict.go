package evaluation

// The verdicts of one test method.
const (
	VerdictPass    = "pass"
	VerdictLost    = "lost"    // the team's change broke what the method checks
	VerdictUnknown = "unknown" // not decidable without a look by hand
	VerdictTimeout = "timeout" // an await ran out; settled by the second run (Rerun)
)

// MethodVerdict is how one test method did, with the evidence an
// adjudicator needs to tell the team's change from the infrastructure.
type MethodVerdict struct {
	Class    string // the full name
	Method   string
	Property string `json:",omitempty"` // P1…P6 for a hidden property method
	Status   string // passed, failed, error, skipped
	Stage    string `json:",omitempty"` // the furthest stage a behaviour method wrote
	Verdict  string // VerdictPass, VerdictLost, VerdictUnknown or VerdictTimeout

	// Evidence: an infrastructure signature in the failure, the frames of
	// the project's own code in it, and the failure's first lines.
	Infrastructure  string   `json:",omitempty"`
	CandidateFrames []string `json:",omitempty"`
	Message         string   `json:",omitempty"`
}
