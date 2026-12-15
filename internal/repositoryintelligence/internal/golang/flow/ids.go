package flow

// IDs returns every FuncID, sorted.
func (g *CallGraph) IDs() []string {
	return g.ids
}
