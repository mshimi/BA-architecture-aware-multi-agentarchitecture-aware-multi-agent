package testing

// Method finds one test method of a run by its class (simple or full name)
// and its name. ok is false when it did not run.
func (s Summary) Method(class, method string) (result MethodResult, ok bool) {
	for _, candidate := range s.Methods {
		if candidate.Method == method && (candidate.Class == class || simpleName(candidate.Class) == class) {
			return candidate, true
		}
	}
	return MethodResult{}, false
}
