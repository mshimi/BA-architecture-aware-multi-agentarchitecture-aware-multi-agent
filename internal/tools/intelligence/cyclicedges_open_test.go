package intelligence

import (
	"slices"
	"testing"
)

// TestCyclicEdgesLeaveOpenModulesOut: notjusttours' shared module is open
// and uses currency and language, which use it back; Spring Modulith does
// not report that as a cycle, so the gate must not count those edges either.
func TestCyclicEdgesLeaveOpenModulesOut(t *testing.T) {
	graph := map[string][]string{
		"shared": {"currency", "language"}, "currency": {"shared"}, "language": {"shared"},
		"catalog": {"review", "shared"}, "review": {"catalog", "shared"},
	}
	open := map[string]bool{"shared": true}
	if got := cyclicEdges(graph, open); !slices.Equal(got, []string{"catalog → review", "review → catalog"}) {
		t.Errorf("got %v", got)
	}
	if got := cyclicEdges(graph, nil); len(got) != 6 {
		t.Errorf("without the open flag every edge of both cycles counts: %v", got)
	}
}
