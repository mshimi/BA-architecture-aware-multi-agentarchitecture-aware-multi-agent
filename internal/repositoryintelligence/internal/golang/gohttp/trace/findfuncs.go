package trace

import (
	"strings"
)

// FindFuncs finds the functions matching a name: a FuncID, or its end
// like "users.UsersLogin", "Handler.Logout" or "auth.Handler.Logout".
func (t *Tracer) FindFuncs(name string) []string {
	var result []string
	for _, id := range t.graph.IDs() {
		if id == name || strings.HasSuffix(id, "."+name) || strings.HasSuffix(id, "/"+name) {
			result = append(result, id)
		}
	}
	return result
}
