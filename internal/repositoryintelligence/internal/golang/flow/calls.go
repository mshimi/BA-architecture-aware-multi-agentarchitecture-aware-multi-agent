package flow

// Calls returns the calls written in a function, in source order.
func (g *CallGraph) Calls(id string) []Call {
	return g.calls[id]
}
