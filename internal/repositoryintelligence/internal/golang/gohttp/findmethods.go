package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// FindMethods finds the production functions matching a name like
// "UsersLogin", "users.UsersLogin" or "auth.Handler.Logout".
func (c *Code) FindMethods(name string) []model.MethodRef {
	var result []model.MethodRef
	for _, id := range c.tracerOnce().FindFuncs(name) {
		if fn, _ := c.graph.Func(id); !fn.Test {
			result = append(result, model.MethodRef{Type: fn.Owner(), Method: fn.Name})
		}
	}
	return result
}
