package springmodulith

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springboot"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/violations"
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Compile-time checks.
var (
	_ model.Knowledge  = knowledge{}
	_ model.Module     = moduleView{}
	_ model.Dependency = dependencyView{}
	_ model.Violation  = violationView{}
)

// knowledge is the result of one analysis. The embedded Code answers the
// questions about methods, endpoints, traces and tests.
type knowledge struct {
	*springboot.Code
	project    config.Project
	modules    []appmodule.Module
	violations []violations.Violation
	warnings   []string
}

func (k knowledge) Modules() []model.Module {
	var result []model.Module
	for _, module := range k.modules {
		result = append(result, moduleView{module: module})
	}
	return result
}

func (k knowledge) Violations() []model.Violation {
	return toModelViolations(k.violations)
}

func (k knowledge) Warnings() []string {
	return k.warnings
}

func toModelViolations(violations []violations.Violation) []model.Violation {
	result := []model.Violation{} // not nil: "checked, nothing found"
	for _, violation := range violations {
		result = append(result, violationView{violation: violation})
	}
	return result
}
