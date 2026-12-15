package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Endpoints returns every endpoint, located at its handler.
func (c *Code) Endpoints() []model.Endpoint {
	var result []model.Endpoint
	for _, endpoint := range c.endpoints {
		item := model.Endpoint{HTTPMethod: endpoint.HTTPMethod, Path: endpoint.Path}
		if fn, found := c.graph.Func(endpoint.Handler); found {
			item.Type = fn.Owner()
			item.Handler = fn.Name
			item.Parameters = fn.Params
			item.ReturnType = fn.Results
			item.File = fn.File
			item.StartLine = fn.StartLine
			item.EndLine = fn.EndLine
		}
		result = append(result, item)
	}
	return result
}
