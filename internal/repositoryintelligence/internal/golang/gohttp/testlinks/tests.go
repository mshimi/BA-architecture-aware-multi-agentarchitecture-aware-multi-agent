package testlinks

// Tests returns every test function that was found.
func (x *Index) Tests() []Test {
	return x.tests
}
