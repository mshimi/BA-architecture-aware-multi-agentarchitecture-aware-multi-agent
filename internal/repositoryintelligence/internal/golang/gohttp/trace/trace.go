package trace

// Trace follows a function up to its callers and down to its callees. A
// function that already appeared in one direction is shown again but not
// expanded a second time, so loops end. Test code is left out: the tests
// of a function are found by the testlinks.Index.
func (t *Tracer) Trace(id string, options Options) Trace {
	owner, name := t.ownerAndName(id)
	trace := Trace{Start: t.complete(Step{Kind: StepStart, Type: owner, Name: name}, id)}

	down := walk{tracer: t, maxLevel: options.Callees, visited: map[string]bool{}}
	down.callees(id, 1)
	trace.Callees = down.steps

	up := walk{tracer: t, maxLevel: options.Callers, visited: map[string]bool{}}
	up.callers(id, 1)
	trace.Callers = up.steps
	return trace
}
