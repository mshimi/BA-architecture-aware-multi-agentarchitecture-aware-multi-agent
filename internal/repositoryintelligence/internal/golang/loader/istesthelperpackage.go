package loader

import (
	"path"
	"strings"
)

// IsTestHelperPackage is true for a package that holds test helpers and
// doubles by its name: mock, mocks, a name ending in "test" or "tests"
// (net/http/httptest, observabilitytest, common/tests), or starting with
// "testutil" or "testhelper".
func IsTestHelperPackage(importPath string) bool {
	last := path.Base(importPath)
	return last == "mock" || last == "mocks" || strings.HasSuffix(last, "test") || strings.HasSuffix(last, "tests") ||
		strings.HasPrefix(last, "testutil") || strings.HasPrefix(last, "testhelper")
}
