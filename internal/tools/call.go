package tools

import (
	"context"
	"sync"
)

// CallInfo says who calls a tool and which guards of the run apply to the
// call. The agent loop puts it into the context of every tool call of a
// task: the loop decides the guards from the role, the tools only apply
// them (run_tests: the planned tests only, or a limit of runs). Without it
// (the toolcall command, the evaluation) no guard applies.
type CallInfo struct {
	TaskID            string
	Role              string   // the role's name, for diagnostics; no tool decides by it
	ExpectedTests     []string // the task's expected_output.tests
	ArchitectureTests []string // the project's architecture test classes, e.g. "ModularityTests"
	Counter           *Counter // calls per tool of this attempt of the task

	// OnlyPlannedTests lets the caller run only the tests its plan names
	// (ExpectedTests and ArchitectureTests), class by class (guard G2).
	OnlyPlannedTests bool
	// MaxTestRuns is how many test runs the caller has in one attempt of
	// the task (guard G10): named test classes that exist only, and the run
	// after the limit is refused. 0: no limit, and the classes are not
	// looked up.
	MaxTestRuns int
}

type callInfoKey struct{}

// WithCall returns a context that tells the tools who calls them.
func WithCall(ctx context.Context, info CallInfo) context.Context {
	return context.WithValue(ctx, callInfoKey{}, info)
}

// CallFrom returns who calls a tool, if the context says so.
func CallFrom(ctx context.Context) (CallInfo, bool) {
	info, ok := ctx.Value(callInfoKey{}).(CallInfo)
	return info, ok
}

// Counter counts the calls of one task per tool; it is safe for concurrent
// use.
type Counter struct {
	mutex  sync.Mutex
	counts map[string]int
}

// NewCounter creates a counter at zero.
func NewCounter() *Counter {
	return &Counter{counts: map[string]int{}}
}

// Add counts one call of a tool and returns the count after it.
func (c *Counter) Add(tool string) int {
	c.mutex.Lock()
	defer c.mutex.Unlock()
	c.counts[tool]++
	return c.counts[tool]
}

// Count returns how often a tool was counted.
func (c *Counter) Count(tool string) int {
	c.mutex.Lock()
	defer c.mutex.Unlock()
	return c.counts[tool]
}
