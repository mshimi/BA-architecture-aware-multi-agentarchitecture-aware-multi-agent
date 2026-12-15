package testing

import (
	"regexp"
	"strings"

	"multi_agent/internal/tools/build"
)

// testArgs are the arguments that run the given tests, or all of them.
func testArgs(system build.System, selectors []string) []string {
	switch system.Name {
	case "maven":
		args := []string{"-B", "-Dstyle.color=never", "-Dsurefire.failIfNoSpecifiedTests=false", "-DfailIfNoTests=false"}
		if len(selectors) > 0 {
			args = append(args, "-Dtest="+strings.Join(selectors, ","))
		}
		return append(args, "test")
	case "gradle":
		args := []string{"--console=plain", "test"}
		for _, selector := range selectors {
			args = append(args, "--tests", strings.Replace(selector, "#", ".", 1))
		}
		return args
	}
	// -vet=off: go test would fail on vet findings in code that compiles;
	// run_tests answers whether the tests pass.
	args := []string{"test", "-count=1", "-vet=off", "-json"}
	if len(selectors) > 0 {
		var names []string
		for _, selector := range selectors {
			names = append(names, regexp.QuoteMeta(selector))
		}
		args = append(args, "-run", "^("+strings.Join(names, "|")+")$")
	}
	return append(args, system.Packages)
}

// reportFolders are where Maven and Gradle write their JUnit reports.
func reportFolders(system build.System) []string {
	switch system.Name {
	case "maven":
		return []string{"target/surefire-reports", "target/failsafe-reports"}
	case "gradle":
		return []string{"build/test-results/test"}
	}
	return nil
}

// selectorPattern is what a test selector may look like: a class, simple or
// with its package, with an optional method after "#", and "*" as a
// wildcard. Nothing that could be read as an option of the build tool.
var selectorPattern = regexp.MustCompile(`^[A-Za-z_*][A-Za-z0-9_$.*]*(#[A-Za-z_*][A-Za-z0-9_$*]*)?$`)

// validSelector checks a test selector from the model.
func validSelector(selector string) bool {
	return selectorPattern.MatchString(selector)
}
