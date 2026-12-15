package flow

// Returns returns the expressions a function returns as its first result.
func (v *Values) Returns(funcID string) []Source {
	return v.returns[funcID]
}
