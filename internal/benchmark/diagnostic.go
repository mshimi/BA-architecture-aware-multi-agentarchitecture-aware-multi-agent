package benchmark

import (
	"encoding/json"
	"fmt"
	"strings"
)

// DiagnosticExpectation is what the isolation diagnostic must observe on
// one patch (verify checks it): whether the sliced context started, which
// modules must be absent from it, and whether the real figures observed
// were non-zero.
type DiagnosticExpectation struct {
	ContextStarted bool     `json:"context_started"`
	ModulesAbsent  []string `json:"modules_absent,omitempty"`
	FiguresNonZero bool     `json:"figures_non_zero"`
}

// diagnosticObservation is the data of an R2 report line, as the
// diagnostic test writes it.
type diagnosticObservation struct {
	ContextStarted   bool               `json:"context_started"`
	ModulesInContext []string           `json:"modules_in_context"`
	FiguresObserved  map[string]float64 `json:"figures_observed"`
}

// Check compares an R2 observation with the expectation and returns the
// first mismatch, or "" when the observation fits.
func (d DiagnosticExpectation) Check(data json.RawMessage) string {
	var observed diagnosticObservation
	if err := json.Unmarshal(data, &observed); err != nil {
		return "the observation is not readable: " + err.Error()
	}
	if observed.ContextStarted != d.ContextStarted {
		return fmt.Sprintf("context started: %v, expected %v", observed.ContextStarted, d.ContextStarted)
	}
	for _, module := range d.ModulesAbsent {
		for _, present := range observed.ModulesInContext {
			if present == module {
				return "module " + module + " is in the context, expected absent"
			}
		}
	}
	nonZero := false
	for _, value := range observed.FiguresObserved {
		nonZero = nonZero || value != 0
	}
	if nonZero != d.FiguresNonZero {
		return fmt.Sprintf("figures non-zero: %v, expected %v (%s)", nonZero, d.FiguresNonZero, figures(observed.FiguresObserved))
	}
	return ""
}

func figures(observed map[string]float64) string {
	var parts []string
	for name, value := range observed {
		parts = append(parts, fmt.Sprintf("%s %v", name, value))
	}
	return strings.Join(parts, ", ")
}
