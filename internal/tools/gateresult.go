package tools

// GateResult is one check of the module rules against the run's start.
// The units compared are cyclic edges (a dependency between two modules
// that lies on a cycle) and the other broken rules (an internal access, a
// dependency outside allowedDependencies), each by identity: an edge is
// "a → b", a rule is "kind: source → target". Messages are not compared,
// because a message changes when a cycle group shrinks or an example type
// changes, and that is not a new violation.
type GateResult struct {
	Violations []string // every broken rule now, as lines for the trace and the report
	Groups     []string // the cycle groups now, verbatim
	Edges      GateDiff // the cyclic edges
	Rules      GateDiff // the other broken rules
}

// GateDiff compares one kind of unit with the run's start.
type GateDiff struct {
	Remaining  int      // there at the start and still there
	Resolved   int      // there at the start, gone now
	Introduced []string // there now, not at the start
}
