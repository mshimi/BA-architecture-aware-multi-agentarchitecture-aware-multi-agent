package agents

import (
	"encoding/json"
)

// The statuses a worker's result can have. Every role's result is an
// object with a status and a summary (see Coder.Result, Tester.Result);
// the orchestrator and the manager read them through the functions below
// instead of decoding the result themselves.
const (
	ResultDone    = "done"    // the task is done (the coder)
	ResultBlocked = "blocked" // the worker could not do its task (every role)
	ResultPassed  = "passed"  // every test that ran passed (the tester)
	ResultFailed  = "failed"  // some tests failed (the tester)
)

// resultFields are the fields of a result that other layers read.
type resultFields struct {
	Status   string   `json:"status"`
	Summary  string   `json:"summary"`
	Failures []string `json:"failures"`
}

// ResultStatus returns the status of a result; "" when it has none.
func ResultStatus(result json.RawMessage) string {
	return fields(result).Status
}

// ResultSummary returns the summary of a result; "" when it has none.
func ResultSummary(result json.RawMessage) string {
	return fields(result).Summary
}

// ResultFailures returns the failures a result lists (the tester's), each
// a failed test with its reason; nil when it has none.
func ResultFailures(result json.RawMessage) []string {
	return fields(result).Failures
}

// Blocked says whether the worker reported that it could not do its task.
func (o Outcome) Blocked() bool {
	return ResultStatus(o.Result) == ResultBlocked
}

func fields(result json.RawMessage) resultFields {
	var read resultFields
	json.Unmarshal(result, &read) // an invalid result has no fields
	return read
}
