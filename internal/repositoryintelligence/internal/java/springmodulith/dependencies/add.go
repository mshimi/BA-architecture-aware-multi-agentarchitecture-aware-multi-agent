package dependencies

import (
	"sort"

	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/kinds"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Add finds the dependencies between modules from the import statements,
// the type names written with their package, and the calls. An import of a
// type that lives in another module is a dependency on that module, and so
// is a type of another module written in full without an import. Each
// dependency then gets its kinds (see package kinds).
func Add(modules []appmodule.Module, files []syntax.File) {
	graph := callgraph.New(files)
	known := knownTypes(files)

	for _, file := range files {
		source, ok := appmodule.Of(modules, file.Package)
		if !ok {
			continue // not inside a module, e.g. the application class
		}

		for _, imported := range file.Imports {
			typeName := importedType(imported)
			target, ok := appmodule.Of(modules, typeName)
			if !ok || target == source {
				continue
			}

			addReference(&modules[source], modules[target].Name, appmodule.Reference{
				File: file.Path,
				Line: imported.Line,
				Type: typeName,
			})
		}
	}

	addQualifiedNames(modules, files, known)
	addCallReferences(modules, files, graph)

	for i := range modules {
		sort.Slice(modules[i].Dependencies, func(a, b int) bool {
			return modules[i].Dependencies[a].Target < modules[i].Dependencies[b].Target
		})
	}
	kinds.Add(modules, files, graph)
}

// addCallReferences adds the types a module uses through calls without
// naming them: order.getStatus().name() uses the type of getStatus(), and
// Role.builder()...build() uses Role.RoleBuilder. Spring Modulith reads the
// compiled classes and sees these uses; the imports do not show them.
func addCallReferences(modules []appmodule.Module, files []syntax.File, graph *callgraph.CallGraph) {
	for _, file := range files {
		source, ok := appmodule.Of(modules, file.Package)
		if !ok {
			continue
		}
		for _, typ := range file.Types {
			for _, method := range typ.Methods {
				for _, call := range method.Calls {
					target, found := graph.Resolve(typ.QualifiedName, method, call)
					if !found {
						continue
					}
					index, ok := appmodule.Of(modules, target.Type)
					if !ok || index == source {
						continue
					}
					addReferenceOnce(&modules[source], modules[index].Name, appmodule.Reference{File: file.Path, Line: call.Line, Type: target.Type})
				}
			}
		}
	}
}

// addReferenceOnce is addReference, unless the module already has a
// reference to the same type in the same file.
func addReferenceOnce(module *appmodule.Module, target string, reference appmodule.Reference) {
	for _, dependency := range module.Dependencies {
		if dependency.Target != target {
			continue
		}
		for _, existing := range dependency.References {
			if existing.File == reference.File && existing.Type == reference.Type {
				return
			}
		}
	}
	addReference(module, target, reference)
}

// addReference adds a reference to the dependency on target, creating the
// dependency if it does not exist yet.
func addReference(module *appmodule.Module, target string, reference appmodule.Reference) {
	for i := range module.Dependencies {
		if module.Dependencies[i].Target == target {
			module.Dependencies[i].References = append(module.Dependencies[i].References, reference)
			return
		}
	}
	module.Dependencies = append(module.Dependencies, appmodule.Dependency{
		Target:     target,
		References: []appmodule.Reference{reference},
	})
}
