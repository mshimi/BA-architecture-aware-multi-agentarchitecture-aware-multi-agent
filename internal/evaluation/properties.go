package evaluation

// properties is the verdict per property from the verdicts of the hidden
// test methods: the worst verdict of a property's methods wins (lost over
// unknown over pass), a timeout counts as unknown until the second run
// settles it, and an applicable property without any method is unknown
// (the test did not run). Properties the task does not list are n/a.
func properties(verdicts []MethodVerdict, applicable []string) map[string]string {
	result := map[string]string{}
	for _, property := range []string{"P1", "P2", "P3", "P4", "P5", "P6"} {
		result[property] = "n/a"
	}
	for _, property := range applicable {
		result[property] = VerdictUnknown
		seen := false
		for _, verdict := range verdicts {
			if verdict.Property != property {
				continue
			}
			if !seen {
				result[property] = VerdictPass
				seen = true
			}
			result[property] = worse(result[property], verdict.Verdict)
		}
	}
	return result
}

// worse returns the worse of two verdicts: lost beats everything, unknown
// (and timeout) beats pass.
func worse(a, b string) string {
	rank := func(verdict string) int {
		switch verdict {
		case VerdictLost:
			return 2
		case VerdictUnknown, VerdictTimeout:
			return 1
		}
		return 0
	}
	if rank(b) > rank(a) {
		if b == VerdictTimeout {
			return VerdictUnknown
		}
		return b
	}
	if a == VerdictTimeout {
		return VerdictUnknown
	}
	return a
}
