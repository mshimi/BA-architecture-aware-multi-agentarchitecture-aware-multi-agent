package discovery

import (
	"sort"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// findModules finds the modules with the given detection strategy, gives
// every file to its module and reads the settings from @ApplicationModule
// in the module's package-info.java.
//
// Not supported yet: nested modules (an annotated package inside a module).
func findModules(basePackage, strategy string, files []syntax.File) []appmodule.Module {
	var modules []appmodule.Module
	for _, pkg := range BasePackages(basePackage, strategy, files) {
		modules = append(modules, appmodule.Module{
			// Like Spring Modulith: the package path below the base package,
			// "com.shop.sales.order" -> "sales.order".
			Name:        strings.TrimPrefix(pkg, basePackage+"."),
			DisplayName: capitalize(lastSegment(pkg)),
			BasePackage: pkg,
		})
	}

	for _, file := range files {
		index, ok := appmodule.Of(modules, file.Package)
		if !ok {
			continue // in the base package itself, or in no module
		}
		module := &modules[index]
		module.Files = append(module.Files, file.Path)

		// The package-info.java of the module's own package holds its settings.
		if file.Package == module.BasePackage && syntax.IsPackageInfo(file) {
			applySettings(module, file.PackageAnnotations)
		}
	}

	sort.Slice(modules, func(i, j int) bool { return modules[i].Name < modules[j].Name })
	return modules
}

// lastSegment returns the part after the last dot: "com.shop.order" -> "order".
func lastSegment(name string) string {
	return name[strings.LastIndex(name, ".")+1:]
}

// applySettings reads @ApplicationModule and stores its settings in module.
func applySettings(module *appmodule.Module, annotations []syntax.Annotation) {
	for _, annotation := range annotations {
		if annotation.Name != "ApplicationModule" &&
			annotation.Name != "org.springframework.modulith.ApplicationModule" {
			continue
		}

		arguments := annotation.Values()

		if values := arguments["id"]; len(values) == 1 {
			module.Name = values[0]
		}
		if values := arguments["displayName"]; len(values) == 1 {
			module.DisplayName = values[0]
		}
		if values := arguments["type"]; len(values) == 1 {
			// Written as OPEN, Type.OPEN or ApplicationModule.Type.OPEN.
			module.Open = strings.HasSuffix(values[0], "OPEN")
		}
		if values, declared := arguments["allowedDependencies"]; declared {
			module.DependenciesRestricted = true
			module.AllowedDependencies = values
		}
	}
}

// capitalize turns "order" into "Order", like Spring Modulith's default
// display name.
func capitalize(name string) string {
	if name == "" {
		return ""
	}
	return strings.ToUpper(name[:1]) + name[1:]
}
