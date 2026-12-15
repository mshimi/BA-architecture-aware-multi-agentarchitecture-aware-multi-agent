package discovery

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/config"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// BasePackages returns the base package of every module:
//
//   - direct-sub-packages: every direct subpackage of the base package that
//     contains Java files;
//   - explicitly-annotated: every package below the base package whose
//     package-info.java has @ApplicationModule or jMolecules' @Module.
func BasePackages(basePackage, strategy string, files []syntax.File) []string {
	seen := map[string]bool{}
	var packages []string

	for _, file := range files {
		pkg := ""
		if strategy == config.StrategyExplicitlyAnnotated {
			if syntax.IsPackageInfo(file) && isModuleAnnotated(file) && strings.HasPrefix(file.Package, basePackage+".") {
				pkg = file.Package
			}
		} else {
			if name := moduleNameOf(basePackage, file.Package); name != "" {
				pkg = basePackage + "." + name
			}
		}

		if pkg != "" && !seen[pkg] {
			seen[pkg] = true
			packages = append(packages, pkg)
		}
	}
	return packages
}

// isModuleAnnotated is true when a package-info.java marks its package as a
// module with @ApplicationModule or jMolecules' @Module.
func isModuleAnnotated(file syntax.File) bool {
	importsJMoleculesModule := false
	for _, imported := range file.Imports {
		if imported.Name == "org.jmolecules.ddd.annotation.Module" {
			importsJMoleculesModule = true
		}
	}

	for _, annotation := range file.PackageAnnotations {
		switch annotation.Name {
		case "ApplicationModule", "org.springframework.modulith.ApplicationModule",
			"org.jmolecules.ddd.annotation.Module":
			return true
		case "Module":
			if importsJMoleculesModule {
				return true
			}
		}
	}
	return false
}

// moduleNameOf returns the module a package belongs to:
// base "com.shop", package "com.shop.order.internal" -> "order".
// It returns "" for the base package itself and for packages outside it.
func moduleNameOf(basePackage, pkg string) string {
	rest, found := strings.CutPrefix(pkg, basePackage+".")
	if !found {
		return ""
	}
	name, _, _ := strings.Cut(rest, ".")
	return name
}
