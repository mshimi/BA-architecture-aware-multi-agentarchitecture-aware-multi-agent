package gomodules

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Compile-time checks.
var (
	_ model.Analyzer   = (*Analyzer)(nil)
	_ model.Knowledge  = knowledge{}
	_ model.Module     = moduleView{}
	_ model.Dependency = dependencyView{}
	_ model.Violation  = violationView{}
)

// Analyzer analyzes a Go project that is split into modules: folders with
// their own internal/ folder.
type Analyzer struct{}

// New creates the analyzer.
func New() *Analyzer {
	return &Analyzer{}
}
