package endpoints

import (
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// mappingAnnotations maps each request mapping annotation to its HTTP
// method. @RequestMapping declares the method in its arguments.
var mappingAnnotations = map[string]string{
	"GetMapping":     "GET",
	"PostMapping":    "POST",
	"PutMapping":     "PUT",
	"DeleteMapping":  "DELETE",
	"PatchMapping":   "PATCH",
	"RequestMapping": "",
}

// Find returns every endpoint of every @RestController and
// @Controller class.
//
// Paths may use constants: @PostMapping(AuditPaths.PUSH) or
// @GetMapping(BASE + "/{id}"). A constant that cannot be found is kept as
// written. Not supported yet: mappings declared on an interface the
// controller implements.
func Find(files []syntax.File) []Endpoint {
	var endpoints []Endpoint
	paths := &pathReader{files: files}

	for _, file := range files {
		for _, typ := range file.Types {
			if !isController(typ) {
				continue
			}

			// A @RequestMapping on the class is a prefix for all its handlers.
			prefixes := []string{""}
			if annotation, found := syntax.FindAnnotation(typ.Annotations, "RequestMapping"); found {
				prefixes = paths.mappingPaths(typ.QualifiedName, annotation)
			}

			for _, method := range typ.Methods {
				for _, annotation := range method.Annotations {
					httpMethods, isMapping := mappingMethods(annotation)
					if !isMapping {
						continue
					}

					for _, prefix := range prefixes {
						for _, path := range paths.mappingPaths(typ.QualifiedName, annotation) {
							for _, httpMethod := range httpMethods {
								endpoints = append(endpoints, Endpoint{
									HTTPMethod: httpMethod,
									Path:       joinPath(prefix, path),
									Controller: typ.QualifiedName,
									Handler:    method.Name,
									ReturnType: method.ReturnType,
									Parameters: method.Parameters,
									File:       file.Path,
									StartLine:  method.StartLine,
									EndLine:    method.EndLine,
								})
							}
						}
					}
				}
			}
		}
	}
	return endpoints
}

// isController is true for classes annotated with @RestController or
// @Controller.
func isController(typ syntax.Type) bool {
	if typ.Kind != "class" {
		return false
	}
	_, rest := syntax.FindAnnotation(typ.Annotations, "RestController")
	_, plain := syntax.FindAnnotation(typ.Annotations, "Controller")
	return rest || plain
}

// mappingMethods returns the HTTP methods of a request mapping annotation.
// The second result is false if the annotation is not a request mapping.
func mappingMethods(annotation syntax.Annotation) ([]string, bool) {
	name := lexical.LastPart(annotation.Name)
	httpMethod, isMapping := mappingAnnotations[name]
	if !isMapping {
		return nil, false
	}
	if httpMethod != "" {
		return []string{httpMethod}, true
	}

	// @RequestMapping(method = RequestMethod.GET) or method = {GET, POST}
	var methods []string
	for _, value := range annotation.Values()["method"] {
		methods = append(methods, lexical.LastPart(value)) // RequestMethod.GET -> GET
	}
	if len(methods) == 0 {
		methods = []string{"ANY"}
	}
	return methods, true
}
