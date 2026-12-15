package discovery

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// Read builds the modules of a program: their packages, exposed
// types and dependencies.
func Read(program *loader.Program) []Module {
	dirs := ModuleDirs(program.Project)
	modules := make([]Module, len(dirs))
	for i, dir := range dirs {
		modules[i] = Module{Name: dir, BasePackage: importPathOfDir(program.Project, dir)}
	}

	for _, pkg := range program.Packages {
		if strings.HasSuffix(pkg.Path, "_test") {
			continue
		}
		index := moduleOfDir(dirs, pkg.Dir)
		if index == -1 {
			continue
		}
		modules[index].Packages = append(modules[index].Packages, pkg.Path)
	}

	for _, typ := range program.Types() {
		index := moduleOfPackage(modules, typ.Package)
		if index == -1 || typ.Test || !typ.Exported || InsideInternal(modules[index], typ.Package) {
			continue
		}
		modules[index].ExposedTypes = append(modules[index].ExposedTypes, typ.QualifiedName())
	}

	addDependencies(program, modules)
	return modules
}

// moduleOfDir returns the module a folder belongs to: the module with the
// longest folder that contains it, or -1.
func moduleOfDir(dirs []string, dir string) int {
	best := -1
	for i, moduleDir := range dirs {
		if dir == moduleDir || strings.HasPrefix(dir, moduleDir+"/") {
			if best == -1 || len(moduleDir) > len(dirs[best]) {
				best = i
			}
		}
	}
	return best
}

// moduleOfPackage returns the module an import path belongs to, or -1.
func moduleOfPackage(modules []Module, importPath string) int {
	best := -1
	for i, module := range modules {
		if importPath == module.BasePackage || strings.HasPrefix(importPath, module.BasePackage+"/") {
			if best == -1 || len(module.BasePackage) > len(modules[best].BasePackage) {
				best = i
			}
		}
	}
	return best
}

// importPathOfDir returns the import path of a project folder.
func importPathOfDir(project gomod.Project, dir string) string {
	mod, found := project.ModOf(dir)
	if !found {
		return dir
	}
	if dir == mod.Dir {
		return mod.Path
	}
	if mod.Dir == "." {
		return mod.Path + "/" + dir
	}
	return mod.Path + "/" + strings.TrimPrefix(strings.TrimPrefix(dir, mod.Dir), "/")
}
