package kinds

import (
	"sort"

	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/events"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// injectionAnnotations mark a field, constructor or method Spring injects into.
var injectionAnnotations = []string{"Autowired", "Inject", "Resource"}

// Add gives every dependency its kinds, by the rules of
// Spring Modulith (DependencyType and QualifiedDependency):
//
//   - entity: the module uses a type of the other module that is a
//     @jakarta.persistence.Entity;
//   - uses_component: a component (a Spring bean) of the module gets a type
//     of the other module injected: as a parameter of its only (or
//     @Autowired) constructor, as an @Autowired/@Inject/@Resource field, or
//     as a parameter of an @Autowired method;
//   - event_listener: a listener method of the module takes an event type of
//     the other module;
//   - default: any other use. Like Spring Modulith's export, default is left
//     out when the dependency has another kind.
func Add(modules []appmodule.Module, files []syntax.File, graph *callgraph.CallGraph) {
	kinds := map[string]map[string]bool{} // "source>target" -> kinds
	add := func(source int, target, kind string) {
		key := modules[source].Name + ">" + target
		if kinds[key] == nil {
			kinds[key] = map[string]bool{}
		}
		kinds[key][kind] = true
	}

	// Every use: entity or default.
	for i, module := range modules {
		for _, dependency := range module.Dependencies {
			for _, reference := range dependency.References {
				typ, _, _ := graph.Type(reference.Type)
				if annotated(typ.Annotations, "Entity") {
					add(i, dependency.Target, Entity)
				} else {
					add(i, dependency.Target, Default)
				}
			}
		}
	}

	// Injections and listeners, read from the types of each module.
	beans := beanTypes(files, graph)
	ownStereotypes := projectStereotypes(files)
	for _, file := range files {
		source, ok := appmodule.Of(modules, file.Package)
		if !ok {
			continue
		}
		for _, typ := range file.Types {
			targetOf := func(typeText string) (string, bool) {
				target := graph.ResolveType(typ.QualifiedName, typeText)
				index, ok := appmodule.Of(modules, target)
				if target == "" || !ok || index == source {
					return "", false
				}
				return modules[index].Name, true
			}

			component := isComponent(typ, ownStereotypes, beans) && !annotated(typ.Annotations, "ConfigurationProperties")
			constructors := constructorsOf(typ)
			for _, constructor := range constructors {
				if len(constructors) != 1 && !annotated(constructor.annotations, injectionAnnotations...) {
					continue
				}
				for _, param := range constructor.params {
					if target, ok := targetOf(param.Type); ok && component {
						add(source, target, UsesComponent)
					}
				}
			}
			for _, field := range typ.Fields {
				if target, ok := targetOf(field.Type); ok && annotated(field.Annotations, injectionAnnotations...) {
					add(source, target, UsesComponent)
				}
			}
			for _, method := range typ.Methods {
				if method.Kind == "constructor" {
					continue
				}
				kind := ""
				switch {
				case annotated(method.Annotations, injectionAnnotations...):
					kind = UsesComponent
				case events.IsListener(method):
					kind = EventListener
				}
				for _, param := range method.Params() {
					if target, ok := targetOf(param.Type); ok && kind != "" {
						add(source, target, kind)
					}
				}
			}
		}
	}

	for i := range modules {
		for j := range modules[i].Dependencies {
			dependency := &modules[i].Dependencies[j]
			dependency.Kinds = kindList(kinds[modules[i].Name+">"+dependency.Target])
		}
	}
}

// kindList returns the kinds sorted, without default when there is another.
func kindList(set map[string]bool) []string {
	if len(set) > 1 {
		delete(set, Default)
	}
	var list []string
	for kind := range set {
		list = append(list, kind)
	}
	sort.Strings(list)
	return list
}
