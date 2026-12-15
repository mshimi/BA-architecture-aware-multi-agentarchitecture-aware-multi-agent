package benchmark

import "strings"

// CandidateFrames returns the stack frames of a failure that lie in the
// project's main code (the team's change can be there), without the test
// classes and the hidden tests. Evidence for the adjudication, never a
// verdict: a database outage throws through repository code the team
// never touched.
func CandidateFrames(text, basePackage string) []string {
	var frames []string
	for _, line := range strings.Split(text, "\n") {
		trimmed := strings.TrimSpace(line)
		if !strings.HasPrefix(trimmed, "at "+basePackage+".") {
			continue
		}
		frame := strings.TrimPrefix(trimmed, "at ")
		class := frame
		if i := strings.LastIndex(class, "("); i >= 0 {
			class = class[:i] // "com.x.Foo.bar" from "com.x.Foo.bar(Foo.java:12)"
		}
		if i := strings.LastIndex(class, "."); i >= 0 {
			class = class[:i] // the class, without the method
		}
		if isTestClass(class) {
			continue
		}
		frames = append(frames, frame)
	}
	return frames
}

// isTestClass says whether a class name is a test or a benchmark class:
// Test, Tests or Diagnostic at the end of its simple name, or a nested
// class of one.
func isTestClass(class string) bool {
	simple := class[strings.LastIndex(class, ".")+1:]
	if i := strings.Index(simple, "$"); i >= 0 {
		simple = simple[:i]
	}
	return strings.HasSuffix(simple, "Test") || strings.HasSuffix(simple, "Tests") || strings.HasSuffix(simple, "Diagnostic")
}
