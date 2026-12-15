package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/endpoints"
)

// RawEndpoints returns the endpoints with all their details.
func (c *Code) RawEndpoints() []endpoints.Endpoint { return c.endpoints }
