package taskcontext

import (
	"context"
	"sort"

	ri "multi_agent/internal/repositoryintelligence"
)

// maxTestTargets limits the Tests questions for one context.
const maxTestTargets = 20

// tests returns the tests that reach the named methods and endpoints, or,
// when the task names none, the methods of the named types; nearest first.
func tests(ctx context.Context, repo ri.RepositoryIntelligence, found []*candidate, types []Type, maxTests int) ([]Test, int) {
	inContext := map[string]bool{}
	for _, item := range types {
		inContext[item.Name] = true
	}
	var targets []string
	for _, candidate := range found {
		if !inContext[candidate.qualified] {
			continue
		}
		targets = append(targets, candidate.endpoints...)
		for _, method := range candidate.methods {
			targets = appendNew(targets, candidate.qualified+"."+method)
		}
	}
	if len(targets) == 0 {
		for _, item := range types {
			if item.rank != 1 {
				continue
			}
			for _, method := range item.Methods {
				if method.Kind == "method" {
					targets = appendNew(targets, item.Name+"."+method.Name)
				}
			}
		}
	}
	if len(targets) > maxTestTargets {
		targets = targets[:maxTestTargets]
	}

	nearest := map[string]Test{}
	for _, target := range targets {
		answer, err := repo.Tests(ctx, target, ri.Filter{Depth: 2, Detail: ri.DetailFull})
		if err != nil {
			continue // e.g. an overloaded name; the agent can ask itself
		}
		for _, test := range answer.Items {
			key := test.Class + "#" + test.Method
			if known, seen := nearest[key]; !seen || test.Level < known.Level {
				nearest[key] = Test{Test: test, Reaches: target}
			}
		}
	}
	var list []Test
	for _, test := range nearest {
		list = append(list, test)
	}
	sort.Slice(list, func(i, j int) bool {
		if list[i].Level != list[j].Level {
			return list[i].Level < list[j].Level
		}
		return list[i].Class+"#"+list[i].Method < list[j].Class+"#"+list[j].Method
	})
	dropped := 0
	if maxTests > 0 && len(list) > maxTests {
		dropped = len(list) - maxTests
		list = list[:maxTests]
	}
	return list, dropped
}
