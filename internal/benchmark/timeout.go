package benchmark

import "strings"

// awaitTimeoutPhrase is what the hidden tests' await helper says when the
// card did not reach the expected state within the wait; the Java side
// uses the same words (BenchmarkFixtures).
const awaitTimeoutPhrase = "did not reach the expected state within"

// IsAwaitTimeout says whether a failure is an await that ran out: the state
// never arrived within the wait, which is either the team's change (the
// refresh is broken) or timing. The evaluation re-runs such a failure once
// before it decides.
func IsAwaitTimeout(text string) bool {
	return strings.Contains(text, "ConditionTimeoutException") || strings.Contains(text, awaitTimeoutPhrase)
}
