package testsupport

// SampleNames returns the names of the sample projects of a language
// ("java" or "go"), in a fixed order.
func SampleNames(language string) []string {
	var names []string
	for _, sample := range samples {
		if sample.Language == language {
			names = append(names, sample.Name)
		}
	}
	return names
}
