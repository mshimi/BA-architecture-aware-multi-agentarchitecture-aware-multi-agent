package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/java/references"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// knowledgeResult is the result of analyzing a monolith. The embedded Code
// answers the questions about methods, endpoints, traces and tests.
type knowledgeResult struct {
	*Code
	references []references.TypeReference
	warnings   []string
}

// Modules returns nothing: a monolith is not split into modules.
func (k knowledgeResult) Modules() []model.Module { return nil }

// Violations returns an empty list: there are no module rules.
func (k knowledgeResult) Violations() []model.Violation { return []model.Violation{} }

func (k knowledgeResult) Warnings() []string { return k.warnings }
