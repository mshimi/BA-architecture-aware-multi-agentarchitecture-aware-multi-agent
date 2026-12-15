package intelligence

import "multi_agent/internal/tools"

// diff compares the units of one kind now with the run's start: how many
// of the start's are still there, how many are gone, and which are new.
func diff(before, now []string) tools.GateDiff {
	known := map[string]bool{}
	for _, unit := range before {
		known[unit] = true
	}
	present := map[string]bool{}
	var result tools.GateDiff
	for _, unit := range now {
		present[unit] = true
		if known[unit] {
			result.Remaining++
		} else {
			result.Introduced = append(result.Introduced, unit)
		}
	}
	for _, unit := range before {
		if !present[unit] {
			result.Resolved++
		}
	}
	return result
}
