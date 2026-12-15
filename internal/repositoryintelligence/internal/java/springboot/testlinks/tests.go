package testlinks

// Tests returns every test method that was found.
func (x *Index) Tests() []Test {
	return x.tests
}
