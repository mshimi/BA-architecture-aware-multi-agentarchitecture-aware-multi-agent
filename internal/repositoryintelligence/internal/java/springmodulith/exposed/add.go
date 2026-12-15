package exposed

import (
	"slices"
	"sort"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Add fills ExposedTypes and NamedInterfaces of every module,
// following Spring Modulith's rules:
//
//   - the public types in the module's base package are exposed;
//   - the public types of a package marked @NamedInterface are exposed;
//   - in an open module every public type is exposed.
func Add(modules []appmodule.Module, files []syntax.File) {

	// First pass: find the named interfaces.
	for _, file := range files {
		index, ok := appmodule.Of(modules, file.Package)
		if !ok || !syntax.IsPackageInfo(file) {
			continue
		}
		name, declared := namedInterfaceName(file)
		if declared {
			modules[index].NamedInterfaces = append(modules[index].NamedInterfaces, appmodule.NamedInterface{
				Name:    name,
				Package: file.Package,
			})
		}
	}

	// Second pass: decide for every type whether it is exposed.
	for _, file := range files {
		index, ok := appmodule.Of(modules, file.Package)
		if !ok {
			continue
		}
		module := &modules[index]

		for _, typ := range file.Types {
			if !isPublic(typ, file) {
				continue
			}

			exposed := module.Open || file.Package == module.BasePackage
			for i := range module.NamedInterfaces {
				if module.NamedInterfaces[i].Package == file.Package {
					module.NamedInterfaces[i].Types = append(module.NamedInterfaces[i].Types, typ.QualifiedName)
					exposed = true
				}
			}

			if exposed {
				module.ExposedTypes = append(module.ExposedTypes, typ.QualifiedName)
			}
		}
	}

	for i := range modules {
		sort.Strings(modules[i].ExposedTypes)
	}
}

// isPublic is true when a type can be seen from other packages: it is
// public, and so is every type it is nested in. Types nested in an
// interface or annotation are public even without the keyword.
func isPublic(typ syntax.Type, file syntax.File) bool {
	current := typ
	for {
		outer, hasOuter := findType(file, current.Outer)

		public := slices.Contains(current.Modifiers, "public")
		if hasOuter && (outer.Kind == "interface" || outer.Kind == "annotation") {
			public = true
		}
		if !public {
			return false
		}
		if !hasOuter {
			return true
		}
		current = outer
	}
}

// findType returns the type with the qualified name from the file.
func findType(file syntax.File, qualifiedName string) (syntax.Type, bool) {
	if qualifiedName == "" {
		return syntax.Type{}, false
	}
	for _, typ := range file.Types {
		if typ.QualifiedName == qualifiedName {
			return typ, true
		}
	}
	return syntax.Type{}, false
}

// namedInterfaceName reads @NamedInterface from a package-info file.
// Without a name, Spring Modulith uses the last part of the package name.
func namedInterfaceName(file syntax.File) (string, bool) {
	for _, annotation := range file.PackageAnnotations {
		if annotation.Name != "NamedInterface" &&
			annotation.Name != "org.springframework.modulith.NamedInterface" {
			continue
		}

		arguments := annotation.Values()
		if values := arguments["value"]; len(values) > 0 {
			return values[0], true
		}
		if values := arguments["name"]; len(values) > 0 {
			return values[0], true
		}
		lastDot := strings.LastIndex(file.Package, ".")
		return file.Package[lastDot+1:], true
	}
	return "", false
}
