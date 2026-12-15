package trace

// Trace follows a method up to its callers and down to its callees, as far
// as the options allow. A method that already appeared in one direction is
// shown again but not expanded a second time, so loops end.
func (t *Tracer) Trace(typeName, methodName string, options Options) Trace {
	trace := Trace{Start: t.complete(Step{Kind: StepStart, Type: typeName, Name: methodName})}

	down := walk{tracer: t, maxLevel: options.Callees, visited: map[string]bool{}}
	down.callees(typeName, methodName, 1)
	trace.Callees = down.steps

	up := walk{tracer: t, maxLevel: options.Callers, visited: map[string]bool{}}
	up.callers(typeName, methodName, 1)
	trace.Callers = up.steps

	return trace
}
