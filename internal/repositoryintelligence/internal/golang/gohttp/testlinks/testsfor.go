package testlinks

// TestsFor returns the tests that reach a function, nearest first.
func (x *Index) TestsFor(funcID string) []Link {
	return x.byFunc[funcID]
}
