package testing

// FailedClasses returns the simple names of the test classes with a failed
// test, sorted.
func (s Summary) FailedClasses() []string {
	var names []string
	for _, class := range s.Classes {
		if class.Failed > 0 {
			names = append(names, simpleName(class.Class))
		}
	}
	return names
}
