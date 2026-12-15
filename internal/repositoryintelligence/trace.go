package repositoryintelligence

import (
	"context"
	"errors"
	"fmt"
	"slices"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Trace follows a target up and down and keeps the steps that pass the
// filter.
func (e *engine) Trace(ctx context.Context, target string, callers, callees int, filter Filter) (TraceResult, error) {
	e.mutex.RLock()
	defer e.mutex.RUnlock()
	s, err := e.prepare(e.capabilities().Traces, filter)
	if err != nil {
		return TraceResult{}, err
	}
	if callers < 0 || callees < 0 {
		return TraceResult{}, fmt.Errorf("%w: callers and callees must not be negative", ErrInvalidFilter)
	}
	method, err := e.findMethod(target)
	if users, ok := e.knowledge.(model.TypeUsers); ok && errors.Is(err, ErrNotFound) {
		return typeUsers(users, target, s, filter)
	}
	if err != nil {
		return TraceResult{}, err
	}

	trace := e.knowledge.Trace(method, callers, callees)
	result := TraceResult{
		Start:   toStep(trace.Start, filter.Detail),
		Callers: filterSteps(trace.Callers, s, filter),
		Callees: filterSteps(trace.Callees, s, filter),
	}
	result.Total = len(result.Callers) + len(result.Callees)
	cutTrace(&result, filter)
	return result, nil
}

// filterSteps keeps the steps that pass Scope and Kinds. A step that is
// left out leaves a gap: the levels of the other steps stay as they are.
func filterSteps(steps []model.Step, s scope, filter Filter) []Step {
	var result []Step
	for _, step := range steps {
		if s.contains(step.Type, step.File) && hasKind(filter.Kinds, step.Kind) {
			result = append(result, toStep(step, filter.Detail))
		}
	}
	return result
}

func toStep(step model.Step, detail Detail) Step {
	item := Step{Level: step.Level, Kind: step.Kind, Type: step.Type, Name: step.Name}
	if atLeast(detail, DetailSignatures) {
		item.Through = step.Through
		item.Endpoint = step.Endpoint
	}
	if atLeast(detail, DetailFull) {
		item.CallLine = step.CallLine
		item.File = step.File
		item.StartLine = step.StartLine
		item.EndLine = step.EndLine
	}
	return item
}

// cutTrace applies Limit and MaxTokens to a trace. It drops one step at a
// time from the deepest level, the last one first, so what is left stays
// connected to the start.
func cutTrace(result *TraceResult, filter Filter) {
	for tooBig(*result, filter) {
		deepest := 0
		for _, step := range result.Callers {
			deepest = max(deepest, step.Level)
		}
		for _, step := range result.Callees {
			deepest = max(deepest, step.Level)
		}
		if deepest == 0 {
			return // only the start is left
		}

		// Callees first: they are usually many more than the callers.
		if i := lastAtLevel(result.Callees, deepest); i != -1 {
			result.Callees = slices.Delete(result.Callees, i, i+1)
		} else {
			i := lastAtLevel(result.Callers, deepest)
			result.Callers = slices.Delete(result.Callers, i, i+1)
		}
		result.Truncated = true
	}
}

// lastAtLevel returns the index of the last step at the level, or -1.
func lastAtLevel(steps []Step, level int) int {
	for i := len(steps) - 1; i >= 0; i-- {
		if steps[i].Level == level {
			return i
		}
	}
	return -1
}

// tooBig reports whether a trace has more steps or tokens than allowed.
func tooBig(result TraceResult, filter Filter) bool {
	steps := len(result.Callers) + len(result.Callees)
	if filter.Limit > 0 && steps > filter.Limit {
		return true
	}
	return filter.MaxTokens > 0 && estimateTokens(result) > filter.MaxTokens
}
