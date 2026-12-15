package trace

// complete fills in where a step's method is declared and its endpoint.
func (t *Tracer) complete(step Step) Step {
	switch step.Kind {
	case StepEvent, StepLibrary, StepGenerated:
		return step // no method in the project's source
	}
	if _, file, found := t.graph.Type(step.Type); found {
		step.File = file.Path
	}
	// A step with a StartLine is one known overload; otherwise the first
	// method with the name stands for all of them.
	for _, method := range t.graph.MethodsNamed(step.Type, step.Name) {
		if step.StartLine == 0 || step.StartLine == method.StartLine {
			step.StartLine = method.StartLine
			step.EndLine = method.EndLine
			break
		}
	}
	step.Endpoint = t.endpoints[step.Type+"."+step.Name]
	return step
}

// undeclaredKind tells where a method comes from that no project source
// declares. An interface, or a class extending a library class, gets it
// from the library (OrderRepository.save from JpaRepository). Otherwise
// it is generated: a record accessor or a Lombok getter.
func (t *Tracer) undeclaredKind(typeName string) string {
	typ, _, found := t.graph.Type(typeName)
	if !found || typ.Kind == "interface" {
		return StepLibrary
	}
	for _, supertype := range typ.Extends {
		if t.graph.ResolveType(typeName, supertype) == "" {
			return StepLibrary // extends a class from a library
		}
	}
	return StepGenerated
}
