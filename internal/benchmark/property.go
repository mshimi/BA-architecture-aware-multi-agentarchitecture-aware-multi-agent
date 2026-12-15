package benchmark

import "strings"

// PropertyOf is the property a hidden test method checks, from its name:
// "p4_figuresReachTheCard" checks P4. "" for a method that is no property.
func PropertyOf(method string) string {
	name, _, found := strings.Cut(method, "_")
	if !found || len(name) < 2 || name[0] != 'p' {
		return ""
	}
	for _, digit := range name[1:] {
		if digit < '0' || digit > '9' {
			return ""
		}
	}
	return "P" + name[1:]
}
