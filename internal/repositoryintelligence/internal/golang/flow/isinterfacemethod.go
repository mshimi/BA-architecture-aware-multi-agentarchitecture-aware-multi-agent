package flow

// IsInterfaceMethod is true for a method declared in a project interface.
func (g *CallGraph) IsInterfaceMethod(id string) bool {
	_, found := g.implementations[id]
	return found
}
