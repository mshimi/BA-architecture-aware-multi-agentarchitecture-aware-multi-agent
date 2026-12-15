package violations

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
)

// Find checks all module rules. The order of the result is
// stable: cycles first, then the other violations by module.
func Find(modules []appmodule.Module) []Violation {
	violations := findCycles(modules)

	for _, source := range modules {
		for _, dependency := range source.Dependencies {
			target := moduleNamed(modules, dependency.Target)
			violations = append(violations, checkInternalAccess(source, target, dependency)...)
			violations = append(violations, checkAllowed(source, target, dependency)...)
		}
	}
	return violations
}

// moduleNamed returns the module with the given name.
func moduleNamed(modules []appmodule.Module, name string) appmodule.Module {
	for _, module := range modules {
		if module.Name == name {
			return module
		}
	}
	return appmodule.Module{}
}
