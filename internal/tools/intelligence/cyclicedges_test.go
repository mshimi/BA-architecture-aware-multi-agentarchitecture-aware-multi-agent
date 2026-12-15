package intelligence

import (
	"slices"
	"testing"
)

// TestCyclicEdges walks the graphs of the Z design (§7, issue 1): one
// removed or added dependency changes several cyclic edges, and the gate
// counts edges, never dependencies.
func TestCyclicEdges(t *testing.T) {
	square := map[string][]string{"A": {"B", "C"}, "B": {"A"}, "C": {"A"}}
	cases := []struct {
		name                            string
		before, after                   map[string][]string
		remaining, resolved, introduced int
		newEdges                        []string
	}{
		{
			name:      "(a) one dependency removed resolves two cyclic edges",
			before:    square,
			after:     map[string][]string{"A": {"C"}, "B": {"A"}, "C": {"A"}},
			remaining: 2, resolved: 2,
		},
		{
			name:      "(b) one removed, one added in the same group",
			before:    square,
			after:     map[string][]string{"A": {"C"}, "B": {"A"}, "C": {"A", "B"}},
			remaining: 3, resolved: 1, introduced: 1, newEdges: []string{"C → B"},
		},
		{
			name:      "(b') one removed, one added that reaches nothing",
			before:    square,
			after:     map[string][]string{"A": {"C"}, "B": {"A", "C"}, "C": {"A"}},
			remaining: 2, resolved: 2,
		},
		{
			name:      "(c) a bridge removed splits a group",
			before:    map[string][]string{"A": {"B"}, "B": {"A", "C"}, "C": {"B"}},
			after:     map[string][]string{"A": {"B"}, "B": {"A"}, "C": {"B"}},
			remaining: 2, resolved: 2,
		},
		{
			name:      "(d) a new dependency merges two groups",
			before:    map[string][]string{"A": {"B"}, "B": {"A", "C"}, "C": {"D"}, "D": {"C"}},
			after:     map[string][]string{"A": {"B"}, "B": {"A", "C"}, "C": {"D"}, "D": {"C", "A"}},
			remaining: 4, introduced: 2, newEdges: []string{"B → C", "D → A"},
		},
	}
	for _, c := range cases {
		t.Run(c.name, func(t *testing.T) {
			d := diff(cyclicEdges(c.before, nil), cyclicEdges(c.after, nil))
			if d.Remaining != c.remaining || d.Resolved != c.resolved || len(d.Introduced) != c.introduced {
				t.Errorf("remaining %d, resolved %d, introduced %d; want %d / %d / %d",
					d.Remaining, d.Resolved, len(d.Introduced), c.remaining, c.resolved, c.introduced)
			}
			if c.newEdges != nil && !slices.Equal(d.Introduced, c.newEdges) {
				t.Errorf("introduced %v, want %v", d.Introduced, c.newEdges)
			}
		})
	}
}

func TestCyclicEdgesLeavesAcyclicDependenciesOut(t *testing.T) {
	graph := map[string][]string{"A": {"B"}, "B": {"A"}, "C": {"A"}, "shared": nil}
	if got := cyclicEdges(graph, nil); !slices.Equal(got, []string{"A → B", "B → A"}) {
		t.Errorf("got %v", got)
	}
	if got := cyclicEdges(map[string][]string{"A": {"B"}, "B": {"C"}}, nil); len(got) != 0 {
		t.Errorf("no cycle, no edge: %v", got)
	}
}
