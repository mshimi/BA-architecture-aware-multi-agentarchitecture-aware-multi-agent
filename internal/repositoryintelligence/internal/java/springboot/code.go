package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/java/sources"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/detect"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/properties"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/testlinks"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/trace"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Code answers the code questions of the model (methods, endpoints,
// traces, tests) for a Spring Boot application. The monolith and the
// modulith analyzer both embed it in their knowledge.
//
// The tracer and the test index are built on the first question that needs
// them, so an analysis that never asks for them stays fast.
type Code struct {
	application detect.Application
	files       []syntax.File
	endpoints   []endpoints.Endpoint

	tracer    *trace.Tracer
	tests     *testlinks.Index
	testFiles []syntax.File // read on the first question about tests
	testsRead bool
}

// NewCode prepares the code questions for an application and its parsed
// production files.
func NewCode(application detect.Application, files []syntax.File) *Code {
	return &Code{
		application: application,
		files:       files,
		endpoints:   endpoints.Resolve(endpoints.Find(files), properties.Read(application.Java)),
	}
}

// testFilesOnce reads the test sources on first use.
func (c *Code) testFilesOnce() ([]syntax.File, error) {
	if !c.testsRead {
		tests, err := sources.ReadTests(c.application.Java)
		if err != nil {
			return nil, err
		}
		c.testFiles, c.testsRead = tests, true
	}
	return c.testFiles, nil
}

// tracerOnce builds the tracer on first use.
func (c *Code) tracerOnce() *trace.Tracer {
	if c.tracer == nil {
		c.tracer = trace.New(c.files, c.endpoints)
	}
	return c.tracer
}
