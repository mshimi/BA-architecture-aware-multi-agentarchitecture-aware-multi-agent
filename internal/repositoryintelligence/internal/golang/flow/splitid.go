package flow

import (
	"strings"
)

// SplitID splits "pkg/path.Type.Method" at its last dot.
func SplitID(id string) (string, string) {
	lastDot := strings.LastIndex(id, ".")
	if lastDot == -1 || lastDot < strings.LastIndex(id, "/") {
		return id, ""
	}
	return id[:lastDot], id[lastDot+1:]
}
