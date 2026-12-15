package violations

import (
	"fmt"
	"slices"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
)

// findCycles reports every group of modules that depend on each other in a
// circle. Two modules are in the same group when each can reach the other
// by following dependencies. One violation per group, with one example
// path such as "order -> payment -> order".
//
// Open modules are left out, as in Spring Modulith: "They are also excluded
// from the cycle detection algorithm" (ApplicationModule.Type.OPEN).
func findCycles(modules []appmodule.Module) []Violation {
	reachable := map[string]map[string]bool{}
	for _, module := range modules {
		reachable[module.Name] = reachableFrom(modules, module.Name)
	}

	var violations []Violation
	grouped := map[string]bool{}

	for _, module := range modules {
		if module.Open || grouped[module.Name] || !reachable[module.Name][module.Name] {
			continue // open, already reported, or not part of any cycle
		}

		group := []string{module.Name}
		for _, other := range modules {
			if other.Name != module.Name &&
				reachable[module.Name][other.Name] && reachable[other.Name][module.Name] {
				group = append(group, other.Name)
			}
		}
		for _, name := range group {
			grouped[name] = true
		}

		path := shortestCycle(modules, module.Name)
		violations = append(violations, Violation{
			Kind:   Cycle,
			Source: module.Name,
			Description: fmt.Sprintf("cycle between modules %s, e.g. %s",
				strings.Join(group, ", "), strings.Join(path, " -> ")),
		})
	}
	return violations
}

// reachableFrom returns every module that can be reached from start by
// following one or more dependencies. start itself is included only if it
// lies on a cycle.
func reachableFrom(modules []appmodule.Module, start string) map[string]bool {
	reached := map[string]bool{}
	queue := dependencyTargets(modules, start)

	for len(queue) > 0 {
		name := queue[0]
		queue = queue[1:]
		if reached[name] {
			continue
		}
		reached[name] = true
		queue = append(queue, dependencyTargets(modules, name)...)
	}
	return reached
}

// shortestCycle returns the shortest path from start back to start,
// e.g. [order payment order].
func shortestCycle(modules []appmodule.Module, start string) []string {
	previous := map[string]string{} // module -> module it was reached from
	queue := []string{}
	for _, target := range dependencyTargets(modules, start) {
		if _, seen := previous[target]; !seen {
			previous[target] = start
			queue = append(queue, target)
		}
	}

	for len(queue) > 0 {
		name := queue[0]
		queue = queue[1:]
		if name == start {
			break
		}
		for _, target := range dependencyTargets(modules, name) {
			if _, seen := previous[target]; !seen {
				previous[target] = name
				queue = append(queue, target)
			}
		}
	}

	// Walk back from start to start, then reverse.
	path := []string{start}
	for current := previous[start]; current != start; current = previous[current] {
		path = append(path, current)
	}
	path = append(path, start)
	slices.Reverse(path)
	return path
}

// dependencyTargets returns the names of the closed modules a module
// depends on. Open modules are skipped because cycles through them do not
// count.
func dependencyTargets(modules []appmodule.Module, name string) []string {
	var targets []string
	for _, dependency := range moduleNamed(modules, name).Dependencies {
		if !moduleNamed(modules, dependency.Target).Open {
			targets = append(targets, dependency.Target)
		}
	}
	return targets
}
