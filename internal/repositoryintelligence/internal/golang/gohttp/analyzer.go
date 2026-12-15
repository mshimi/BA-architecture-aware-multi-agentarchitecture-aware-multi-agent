package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Compile-time checks.
var (
	_ model.Analyzer  = (*Analyzer)(nil)
	_ model.Knowledge = knowledge{}
)

// Analyzer handles any Go project as one monolith: functions, endpoints,
// traces and tests, but no modules.
//
// It is the fallback for analyzers that know modules, such as gomodules,
// and must be registered after them.
type Analyzer struct{}

// New creates the analyzer.
func New() *Analyzer {
	return &Analyzer{}
}
