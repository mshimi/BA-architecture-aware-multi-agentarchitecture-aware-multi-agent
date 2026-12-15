package violations

import (
	"fmt"
	"sort"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
)

// findCycles reports every group of modules that depend on each other in a
// circle, once, with one shortest example path.
func findCycles(modules []discovery.Module) []Violation {
	var violations []Violation
	grouped := map[string]bool{}
	for _, module := range modules {
		reachable := reachableFrom(modules, module.Name)
		if grouped[module.Name] || !reachable[module.Name] {
			continue
		}
		group := []string{module.Name}
		for _, other := range modules {
			if other.Name != module.Name && reachable[other.Name] && reachableFrom(modules, other.Name)[module.Name] {
				group = append(group, other.Name)
			}
		}
		for _, name := range group {
			grouped[name] = true
		}
		violations = append(violations, Violation{
			Kind:   Cycle,
			Source: module.Name,
			Description: fmt.Sprintf("cycle between modules %s, e.g. %s",
				strings.Join(group, ", "), strings.Join(shortestCycle(modules, module.Name), " -> ")),
		})
	}
	return violations
}

// reachableFrom returns the modules reachable from start through one or
// more dependencies; start itself only when it lies on a cycle.
func reachableFrom(modules []discovery.Module, start string) map[string]bool {
	reached := map[string]bool{}
	queue := targetsOf(modules, start)
	for len(queue) > 0 {
		name := queue[0]
		queue = queue[1:]
		if reached[name] {
			continue
		}
		reached[name] = true
		queue = append(queue, targetsOf(modules, name)...)
	}
	return reached
}

// shortestCycle returns the shortest path from start back to start.
func shortestCycle(modules []discovery.Module, start string) []string {
	previous := map[string]string{}
	queue := []string{}
	for _, target := range targetsOf(modules, start) {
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
		for _, target := range targetsOf(modules, name) {
			if _, seen := previous[target]; !seen {
				previous[target] = name
				queue = append(queue, target)
			}
		}
	}
	path := []string{start}
	for name := previous[start]; name != start && name != ""; name = previous[name] {
		path = append([]string{name}, path...)
	}
	return append([]string{start}, path...)
}

func targetsOf(modules []discovery.Module, name string) []string {
	var targets []string
	index := moduleIndex(modules, name)
	if index == -1 {
		return nil
	}
	for _, dependency := range modules[index].Dependencies {
		targets = append(targets, dependency.Target)
	}
	sort.Strings(targets)
	return targets
}

func moduleIndex(modules []discovery.Module, name string) int {
	for i, module := range modules {
		if module.Name == name {
			return i
		}
	}
	return -1
}
