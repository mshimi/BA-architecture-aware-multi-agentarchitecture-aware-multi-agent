package gohttp

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/testlinks"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// TestsFor returns the tests that reach a function, nearest first.
func (c *Code) TestsFor(method model.MethodRef) ([]model.TestLink, error) {
	if c.tests == nil {
		c.tests = testlinks.New(c.graph, c.endpoints, model.MaxTestLevel)
	}
	var result []model.TestLink
	for _, link := range c.tests.TestsFor(method.Type + "." + method.Method) {
		result = append(result, model.TestLink{
			// The package of the folder: tests in package x_test belong to x.
			Class:     strings.TrimSuffix(link.Test.Package, "_test"),
			Method:    link.Test.Name,
			File:      link.Test.File,
			StartLine: link.Test.StartLine,
			EndLine:   link.Test.EndLine,
			Level:     link.Level,
			Via:       link.Via,
			Endpoint:  link.Endpoint,
		})
	}
	return result, nil
}
