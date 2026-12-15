package springmodulith

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Compile-time check: Analyzer must implement model.Analyzer.
var _ model.Analyzer = (*Analyzer)(nil)

// Analyzer analyzes a Spring Boot + Spring Modulith project.
type Analyzer struct{}

// New creates the analyzer.
func New() *Analyzer {
	return &Analyzer{}
}
