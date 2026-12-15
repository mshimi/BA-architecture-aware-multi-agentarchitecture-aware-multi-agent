package gohttp

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// knowledge is the result of analyzing a Go monolith.
type knowledge struct {
	*Code
}

// Modules returns nothing: a monolith is not split into modules.
func (k knowledge) Modules() []model.Module { return nil }

// Violations returns an empty list: there are no module rules.
func (k knowledge) Violations() []model.Violation { return []model.Violation{} }

// Warnings returns nothing for now.
func (k knowledge) Warnings() []string { return nil }
