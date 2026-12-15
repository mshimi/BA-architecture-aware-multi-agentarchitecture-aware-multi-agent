package kinds

import (
	"multi_agent/internal/repositoryintelligence/internal/java/callgraph"
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/events"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// stereotypes make a class a Spring component, directly or through an
// annotation of the project that carries one of them.
var stereotypes = []string{
	"Component", "Service", "Repository", "Controller", "RestController",
	"Configuration", "ControllerAdvice", "RestControllerAdvice",
}

// isComponent is true for a Spring bean: a class with a stereotype (also
// one of the project's own), a class with an event listener method, or a
// type returned by a @Bean method.
func isComponent(typ syntax.Type, ownStereotypes map[string]bool, beans map[string]bool) bool {
	if annotated(typ.Annotations, stereotypes...) || beans[typ.QualifiedName] {
		return true
	}
	for _, annotation := range typ.Annotations {
		if ownStereotypes[lexical.LastPart(annotation.Name)] {
			return true
		}
	}
	for _, method := range typ.Methods {
		if events.IsListener(method) {
			return true
		}
	}
	return false
}

// projectStereotypes returns the simple names of the project's annotations
// that make a class a component, such as @UseCase annotated with @Service.
func projectStereotypes(files []syntax.File) map[string]bool {
	found := map[string]bool{}
	for changed := true; changed; {
		changed = false
		for _, file := range files {
			for _, typ := range file.Types {
				if typ.Kind != "annotation" || found[typ.Name] {
					continue
				}
				carries := annotated(typ.Annotations, stereotypes...)
				for _, annotation := range typ.Annotations {
					if found[lexical.LastPart(annotation.Name)] {
						carries = true
					}
				}
				if carries {
					found[typ.Name] = true
					changed = true
				}
			}
		}
	}
	return found
}

// beanTypes returns the project types returned by @Bean methods.
func beanTypes(files []syntax.File, graph *callgraph.CallGraph) map[string]bool {
	beans := map[string]bool{}
	for _, file := range files {
		for _, typ := range file.Types {
			for _, method := range typ.Methods {
				if annotated(method.Annotations, "Bean") {
					if resolved := graph.ResolveType(typ.QualifiedName, method.ReturnType); resolved != "" {
						beans[resolved] = true
					}
				}
			}
		}
	}
	return beans
}

// annotated is true when one of the names is among the annotations,
// written simple or qualified.
func annotated(annotations []syntax.Annotation, names ...string) bool {
	for _, annotation := range annotations {
		for _, name := range names {
			if lexical.LastPart(annotation.Name) == name {
				return true
			}
		}
	}
	return false
}
