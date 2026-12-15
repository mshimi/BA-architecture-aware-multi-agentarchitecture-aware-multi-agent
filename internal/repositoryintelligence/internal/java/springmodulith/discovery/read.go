package discovery

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/dependencies"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/exposed"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Read finds the modules with the given detection strategy and
// fills in their exposed types, dependencies and endpoints.
func Read(basePackage, strategy string, files []syntax.File) []appmodule.Module {
	modules := findModules(basePackage, strategy, files)
	exposed.Add(modules, files)
	dependencies.Add(modules, files)
	addEndpoints(modules, files)
	return modules
}

// addEndpoints gives every module the endpoints of the controllers inside
// it. Controllers outside of all modules are left out.
func addEndpoints(modules []appmodule.Module, files []syntax.File) {
	for _, endpoint := range endpoints.Find(files) {
		index, ok := appmodule.Of(modules, endpoint.Controller)
		if ok {
			modules[index].Endpoints = append(modules[index].Endpoints, endpoint)
		}
	}
}
