package testing

// Class sums up the test classes of a run with this simple or full name,
// e.g. "ModularityTests". A class that did not run gives zero tests.
func (s Summary) Class(name string) ClassResult {
	result := ClassResult{Class: name}
	for _, class := range s.Classes {
		if class.Class == name || simpleName(class.Class) == name {
			result.Tests += class.Tests
			result.Failed += class.Failed
		}
	}
	return result
}
