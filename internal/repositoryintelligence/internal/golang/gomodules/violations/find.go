package violations

import (
	"fmt"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomodules/discovery"
)

// Find checks the module rules: no cycles between modules, and
// no imports of another module's internal/ packages. The Go compiler stops
// the second one, so it only shows up in code that does not build.
func Find(modules []discovery.Module) []Violation {
	violations := findCycles(modules)
	for _, source := range modules {
		for _, dependency := range source.Dependencies {
			target := modules[moduleIndex(modules, dependency.Target)]
			var internal []discovery.Reference
			for _, reference := range dependency.References {
				if discovery.InsideInternal(target, reference.Package) {
					internal = append(internal, reference)
				}
			}
			if len(internal) > 0 {
				violations = append(violations, Violation{
					Kind:        InternalAccess,
					Source:      source.Name,
					Target:      target.Name,
					Description: fmt.Sprintf("module %s imports %s, which is internal to module %s", source.Name, internal[0].Package, target.Name),
					References:  internal,
				})
			}
		}
	}
	return violations
}
