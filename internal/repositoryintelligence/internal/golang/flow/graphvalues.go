package flow

// Values returns the value flow index of the program.
func (g *CallGraph) Values() *Values {
	return g.values
}
