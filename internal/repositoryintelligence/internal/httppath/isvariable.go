package httppath

import (
	"strings"
)

// IsVariable is true for a path variable: {id} (Spring, chi, gorilla),
// :id (Gin, Echo), <id> (ozzo-routing), or {} for an unknown value.
func IsVariable(segment string) bool {
	return (strings.HasPrefix(segment, "{") && strings.HasSuffix(segment, "}")) ||
		(strings.HasPrefix(segment, "<") && strings.HasSuffix(segment, ">")) ||
		strings.HasPrefix(segment, ":")
}
