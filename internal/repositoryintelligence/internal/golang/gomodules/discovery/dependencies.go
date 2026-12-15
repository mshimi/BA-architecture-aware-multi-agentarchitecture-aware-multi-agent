package discovery

import (
	"sort"
	"strconv"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// addDependencies finds the imports from one module into another in the
// production files.
func addDependencies(program *loader.Program, modules []Module) {
	targets := map[int]map[int][]Reference{} // source module -> target module -> references
	for _, pkg := range program.Packages {
		source := moduleOfPackage(modules, strings.TrimSuffix(pkg.Path, "_test"))
		if source == -1 {
			continue
		}
		for _, file := range pkg.Files {
			if file.Test {
				continue
			}
			for _, spec := range file.Syntax.Imports {
				imported, err := strconv.Unquote(spec.Path.Value)
				if err != nil {
					continue
				}
				target := moduleOfPackage(modules, imported)
				if target == -1 || target == source {
					continue
				}
				_, line := program.Position(spec.Pos())
				if targets[source] == nil {
					targets[source] = map[int][]Reference{}
				}
				targets[source][target] = append(targets[source][target], Reference{File: file.Path, Line: line, Package: imported})
			}
		}
	}

	for source := range modules {
		var indexes []int
		for target := range targets[source] {
			indexes = append(indexes, target)
		}
		sort.Ints(indexes)
		for _, target := range indexes {
			modules[source].Dependencies = append(modules[source].Dependencies, Dependency{
				Target:     modules[target].Name,
				References: targets[source][target],
			})
		}
	}
}
