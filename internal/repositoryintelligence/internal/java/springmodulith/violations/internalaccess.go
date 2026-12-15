package violations

import (
	"fmt"
	"slices"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
)

// checkInternalAccess reports references to types the target does not expose.
func checkInternalAccess(source, target appmodule.Module, dependency appmodule.Dependency) []Violation {
	var internal []appmodule.Reference
	for _, reference := range dependency.References {
		if len(interfacesContaining(target, reference.Type)) == 0 {
			internal = append(internal, reference)
		}
	}
	if len(internal) == 0 {
		return nil
	}

	return []Violation{{
		Kind:   InternalAccess,
		Source: source.Name,
		Target: target.Name,
		Description: fmt.Sprintf("module %s uses %d internal type(s) of module %s, e.g. %s",
			source.Name, len(internal), target.Name, internal[0].Type),
		References: internal,
	}}
}

// interfacesContaining returns the interfaces of the target module through
// which a type (or a package imported with .*) is visible:
// "" for the module's own API, or the names of its named interfaces.
// An empty result means the type is internal.
func interfacesContaining(target appmodule.Module, name string) []string {
	var interfaces []string

	// import com.shop.order.* : a whole package
	if pkg, isPackage := strings.CutSuffix(name, ".*"); isPackage {
		if target.Open || pkg == target.BasePackage {
			interfaces = append(interfaces, "")
		}
		for _, named := range target.NamedInterfaces {
			if named.Package == pkg {
				interfaces = append(interfaces, named.Name)
			}
		}
		return interfaces
	}

	// a single type
	inNamedInterface := false
	for _, named := range target.NamedInterfaces {
		if slices.Contains(named.Types, name) {
			interfaces = append(interfaces, named.Name)
			inNamedInterface = true
		}
	}
	if slices.Contains(target.ExposedTypes, name) && !inNamedInterface {
		interfaces = append(interfaces, "")
	}
	return interfaces
}
