package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/testlinks"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// TestsFor returns the tests that reach a method, nearest first. The test
// sources are read on the first call.
func (c *Code) TestsFor(method model.MethodRef) ([]model.TestLink, error) {
	if c.tests == nil {
		tests, err := c.testFilesOnce()
		if err != nil {
			return nil, err
		}
		c.tests = testlinks.New(c.files, tests, c.endpoints, model.MaxTestLevel)
	}

	var result []model.TestLink
	for _, link := range c.tests.TestsFor(method.Type, method.Method) {
		result = append(result, model.TestLink{
			Class:     link.Test.Class,
			Method:    link.Test.Method,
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
