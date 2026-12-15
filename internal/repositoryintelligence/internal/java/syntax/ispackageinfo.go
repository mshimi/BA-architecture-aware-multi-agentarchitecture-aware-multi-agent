package syntax

import (
	"strings"
)

// IsPackageInfo is true for a package-info.java file, which holds the
// annotations of its package.
func IsPackageInfo(file File) bool {
	return strings.HasSuffix(file.Path, "package-info.java")
}
