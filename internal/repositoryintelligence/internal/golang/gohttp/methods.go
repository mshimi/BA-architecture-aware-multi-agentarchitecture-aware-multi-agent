package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Methods returns every function and method of the production code.
func (c *Code) Methods() []model.Method {
	var methods []model.Method
	for _, id := range c.graph.IDs() {
		fn, _ := c.graph.Func(id)
		if fn.Test {
			continue
		}
		kind := "function"
		if fn.Receiver != "" {
			kind = "method"
		}
		methods = append(methods, model.Method{
			Type:       fn.Owner(),
			Name:       fn.Name,
			Kind:       kind,
			Parameters: fn.Params,
			ReturnType: fn.Results,
			File:       fn.File,
			StartLine:  fn.StartLine,
			EndLine:    fn.EndLine,
		})
	}
	return methods
}
