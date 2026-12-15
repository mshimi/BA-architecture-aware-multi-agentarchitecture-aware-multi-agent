package callgraph

// Overriders returns the subtypes that declare their own version of a
// method: for an interface method, the implementations.
func (g *CallGraph) Overriders(typeName, methodName string) []string {
	var result []string
	for _, subtype := range g.subtypes[typeName] {
		if len(g.MethodsNamed(subtype, methodName)) > 0 {
			result = append(result, subtype)
		}
	}
	return result
}
