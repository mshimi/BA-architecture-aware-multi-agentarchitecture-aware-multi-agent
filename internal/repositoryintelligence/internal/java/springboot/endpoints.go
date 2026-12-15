package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Endpoints returns every HTTP endpoint.
func (c *Code) Endpoints() []model.Endpoint {
	var result []model.Endpoint
	for _, endpoint := range c.endpoints {
		result = append(result, model.Endpoint{
			HTTPMethod: endpoint.HTTPMethod,
			Path:       endpoint.Path,
			Type:       endpoint.Controller,
			Handler:    endpoint.Handler,
			Parameters: endpoint.Parameters,
			ReturnType: endpoint.ReturnType,
			File:       endpoint.File,
			StartLine:  endpoint.StartLine,
			EndLine:    endpoint.EndLine,
		})
	}
	return result
}
