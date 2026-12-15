package violations

import (
	"fmt"
	"slices"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
)

// checkAllowed reports references that allowedDependencies does not permit.
// Entries are written as "order" (the module's own API), "order::api" (one
// named interface) or "order::*" (every named interface).
func checkAllowed(source, target appmodule.Module, dependency appmodule.Dependency) []Violation {
	if !source.DependenciesRestricted {
		return nil
	}

	var forbidden []appmodule.Reference
	for _, reference := range dependency.References {
		interfaces := interfacesContaining(target, reference.Type)
		if !isAllowed(source.AllowedDependencies, target.Name, interfaces) {
			forbidden = append(forbidden, reference)
		}
	}
	if len(forbidden) == 0 {
		return nil
	}

	return []Violation{{
		Kind:   NotAllowed,
		Source: source.Name,
		Target: target.Name,
		Description: fmt.Sprintf("module %s may only use %v, but uses module %s",
			source.Name, source.AllowedDependencies, target.Name),
		References: forbidden,
	}}
}

// isAllowed checks one use of the target against the allowed list.
func isAllowed(allowed []string, target string, interfaces []string) bool {
	for _, entry := range allowed {
		entry = strings.ReplaceAll(entry, " ", "") // "order :: api" -> "order::api"

		switch {
		case entry == target:
			if slices.Contains(interfaces, "") {
				return true
			}
		case entry == target+"::*":
			if len(interfaces) > 0 {
				return true
			}
		default:
			for _, name := range interfaces {
				if name != "" && entry == target+"::"+name {
					return true
				}
			}
		}
	}
	return false
}
