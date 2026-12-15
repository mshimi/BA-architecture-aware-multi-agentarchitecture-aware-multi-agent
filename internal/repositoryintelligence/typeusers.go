package repositoryintelligence

import (
	"fmt"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Kinds of the steps that answer "who uses this type?".
const (
	kindType = "type" // the start: the type that is asked about
	kindUses = "uses" // a production type that uses it
	kindTest = "test" // a test class that uses it
)

// typeUsers answers Trace for a type instead of a method: the start is the
// type, the callers are the types that use it, the tests included, all on
// level 1. A type is used through its name (imports, fields, parameters,
// calls), so this also finds the users a method trace cannot show, e.g.
// of a record that is only passed around.
func typeUsers(users model.TypeUsers, target string, s scope, filter Filter) (TraceResult, error) {
	found := users.FindTypes(target)
	switch len(found) {
	case 0:
		return TraceResult{}, fmt.Errorf("%w: %q", ErrNotFound, target)
	case 1:
	default:
		return TraceResult{}, fmt.Errorf("%w: %q matches %s", ErrAmbiguous, target, strings.Join(found, ", "))
	}
	uses, err := users.UsersOf(found[0])
	if err != nil {
		return TraceResult{}, err
	}

	var steps []model.Step
	for _, use := range uses {
		kind := kindUses
		if use.Test {
			kind = kindTest
		}
		steps = append(steps, model.Step{Level: 1, Kind: kind, Type: use.From, File: use.File, CallLine: use.Line})
	}
	result := TraceResult{
		Start:   Step{Kind: kindType, Type: found[0]},
		Callers: filterSteps(steps, s, filter),
	}
	result.Total = len(result.Callers)
	cutTrace(&result, filter)
	return result, nil
}
