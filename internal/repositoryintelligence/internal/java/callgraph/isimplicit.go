package callgraph

// IsImplicit is true when every method of the name is written by the
// compiler or Lombok (a record accessor, a getter, a builder method).
func (g *CallGraph) IsImplicit(typeName, methodName string) bool {
	methods := g.MethodsNamed(typeName, methodName)
	for _, method := range methods {
		if !method.Implicit {
			return false
		}
	}
	return len(methods) > 0
}
