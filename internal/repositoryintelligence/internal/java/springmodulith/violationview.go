package springmodulith

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/violations"
)

// violationView shows a Violation through the model.Violation interface.
type violationView struct {
	violation violations.Violation
}

func (v violationView) Kind() string { return v.violation.Kind }

func (v violationView) Source() string { return v.violation.Source }

func (v violationView) Target() string { return v.violation.Target }

func (v violationView) Message() string { return v.violation.Description }
