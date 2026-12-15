package evaluation

import (
	"context"

	"multi_agent/internal/tools/testing"
)

// Rerun is the timeout route's second run: the classes of the methods
// whose first failure was an await timeout ran once more on the same
// change, and their second verdicts decide.
type Rerun struct {
	Classes []string
	Methods []MethodVerdict // the timed-out methods after the second run
}

// settleTimeouts runs the classes of the timed-out methods once more and
// settles each method by the design's table: timeout again is lost (the
// state never arrives), a pass is unknown (timing or infrastructure
// suspected), another failure is lost (the state arrived, wrong), an
// exception is unknown, and a method that did not run again makes the
// evaluation undecidable. Nothing happens when no method timed out.
func (e Evaluator) settleTimeouts(ctx context.Context, verdicts []MethodVerdict, flaky []string, hidden bool, basePackage string) (settled []MethodVerdict, rerun *Rerun, undecidable string) {
	var classes []string
	seen := map[string]bool{}
	for _, verdict := range verdicts {
		if verdict.Verdict == VerdictTimeout && !seen[verdict.Class] {
			seen[verdict.Class] = true
			classes = append(classes, verdict.Class)
		}
	}
	if len(classes) == 0 {
		return verdicts, nil, ""
	}

	second := testing.Run(ctx, e.Workspace, classes, e.TestTimeout)
	rerun = &Rerun{Classes: classes}
	for i, verdict := range verdicts {
		if verdict.Verdict != VerdictTimeout {
			continue
		}
		result, ok := second.Method(verdict.Class, verdict.Method)
		if !ok {
			undecidable = "the second run of " + verdict.Class + " reported no result for " + verdict.Method
			verdicts[i].Verdict = VerdictUnknown
			continue
		}
		again := classify([]testing.MethodResult{result}, nil, flaky, hidden, basePackage)[0]
		again.Property, again.Stage = verdict.Property, verdict.Stage
		switch result.Status {
		case "passed":
			verdicts[i].Verdict = VerdictUnknown
		case "failed":
			verdicts[i].Verdict = VerdictLost
		default:
			verdicts[i].Verdict = VerdictUnknown
		}
		again.Verdict = verdicts[i].Verdict
		rerun.Methods = append(rerun.Methods, again)
	}
	return verdicts, rerun, undecidable
}
