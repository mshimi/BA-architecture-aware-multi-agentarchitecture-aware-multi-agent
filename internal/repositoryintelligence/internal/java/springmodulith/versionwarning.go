package springmodulith

import (
	"fmt"
	"strconv"
	"strings"
)

// checkedMajor and checkedMinor are the newest Spring Modulith version the
// rules here were checked against with Spring Modulith itself: the sample
// projects use 1.3.1, 2.0.5, 2.0.6 and 2.1.1.
const (
	checkedMajor = 2
	checkedMinor = 1
)

// versionWarning returns a warning when the project uses a newer Spring
// Modulith than the rules were checked against: a newer version may detect
// modules or dependencies differently. A version that is not written as
// numbers (e.g. a property) gives no warning.
func versionWarning(version string) string {
	parts := strings.Split(version, ".")
	if len(parts) < 2 {
		return ""
	}
	major, errMajor := strconv.Atoi(parts[0])
	minor, errMinor := strconv.Atoi(parts[1])
	if errMajor != nil || errMinor != nil {
		return ""
	}
	if major < checkedMajor || (major == checkedMajor && minor <= checkedMinor) {
		return ""
	}
	return fmt.Sprintf("the project uses Spring Modulith %s; the module and dependency rules were checked against Spring Modulith up to %d.%d.x, so a newer rule may not be applied yet", version, checkedMajor, checkedMinor)
}
