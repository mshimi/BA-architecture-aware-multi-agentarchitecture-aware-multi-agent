package httppath

import (
	"strings"
)

// Segments splits a path into its parts: "/api/orders/" -> [api orders].
func Segments(path string) []string {
	path = strings.Trim(path, "/")
	if path == "" {
		return nil
	}
	return strings.Split(path, "/")
}
