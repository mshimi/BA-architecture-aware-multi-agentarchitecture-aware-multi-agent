package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Program returns the loaded program.
func (c *Code) Program() *loader.Program { return c.program }
