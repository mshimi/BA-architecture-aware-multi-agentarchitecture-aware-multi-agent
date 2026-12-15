package testlinks

// TestsFor returns the tests that reach a production method, nearest first.
func (x *Index) TestsFor(typeName, methodName string) []Link {
	return x.byMethod[typeName+"."+methodName]
}
