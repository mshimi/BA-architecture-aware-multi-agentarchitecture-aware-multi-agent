package gomodules

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/violations"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// knowledge is the result of one analysis. The embedded Code answers the
// questions about functions, endpoints, traces and tests.
type knowledge struct {
	*gohttp.Code
	modules    []discovery.Module
	violations []violations.Violation
}

func (k knowledge) Modules() []model.Module {
	var result []model.Module
	for _, module := range k.modules {
		result = append(result, moduleView{module: module})
	}
	return result
}

func (k knowledge) Violations() []model.Violation { return toModelViolations(k.violations) }

func (k knowledge) Warnings() []string { return nil }

func toModelViolations(violations []violations.Violation) []model.Violation {
	result := []model.Violation{} // not nil: "checked, nothing found"
	for _, violation := range violations {
		result = append(result, violationView{violation: violation})
	}
	return result
}
