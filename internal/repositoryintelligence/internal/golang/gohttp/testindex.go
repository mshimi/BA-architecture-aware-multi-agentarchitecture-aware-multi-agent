package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/testlinks"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// TestIndex returns the test index, built on first use.
func (c *Code) TestIndex() *testlinks.Index {
	if c.tests == nil {
		c.tests = testlinks.New(c.graph, c.endpoints, model.MaxTestLevel)
	}
	return c.tests
}
