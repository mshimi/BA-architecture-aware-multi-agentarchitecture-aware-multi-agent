package kinds

import (
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// constructor is one constructor of a type: its annotations and parameters.
type constructor struct {
	annotations []syntax.Annotation
	params      []syntax.Param
}

// constructorsOf returns the constructors a type has once compiled: the
// written ones, the canonical constructor of a record, the ones Lombok
// writes (@RequiredArgsConstructor, @AllArgsConstructor, @NoArgsConstructor,
// and those implied by @Data, @Value and @Builder), or else the default
// constructor without parameters.
func constructorsOf(typ syntax.Type) []constructor {
	var result []constructor
	for _, method := range typ.Methods {
		if method.Kind == "constructor" && !method.Implicit {
			result = append(result, constructor{annotations: method.Annotations, params: method.Params()})
		}
	}
	written := len(result) > 0

	if typ.Kind == "record" {
		canonical := true
		for _, c := range result {
			if len(c.params) == len(typ.Components) {
				canonical = false // written out in the source
			}
		}
		if canonical {
			var params []syntax.Param
			for _, component := range typ.Components {
				params = append(params, syntax.Param{Name: component.Name, Type: component.Type})
			}
			result = append(result, constructor{params: params})
		}
		return result
	}

	required := annotated(typ.Annotations, "RequiredArgsConstructor") || (annotated(typ.Annotations, "Data") && !written)
	all := annotated(typ.Annotations, "AllArgsConstructor") ||
		(annotated(typ.Annotations, "Value", "Builder") && !written && !annotated(typ.Annotations, "RequiredArgsConstructor", "NoArgsConstructor"))
	if required {
		result = append(result, constructor{params: fieldParams(typ, true)})
	}
	if all {
		result = append(result, constructor{params: fieldParams(typ, false)})
	}
	if annotated(typ.Annotations, "NoArgsConstructor") {
		result = append(result, constructor{})
	}
	if len(result) == 0 && typ.Kind != "interface" && typ.Kind != "annotation" {
		result = append(result, constructor{}) // the default constructor
	}
	return result
}

// fieldParams returns the fields Lombok makes constructor parameters of:
// all instance fields, or, for @RequiredArgsConstructor, the final ones and
// the @NonNull ones that have no initializer.
func fieldParams(typ syntax.Type, requiredOnly bool) []syntax.Param {
	var params []syntax.Param
	for _, field := range typ.Fields {
		if has(field.Modifiers, "static") {
			continue
		}
		if requiredOnly {
			required := (has(field.Modifiers, "final") || annotated(field.Annotations, "NonNull")) && field.Initializer == ""
			if !required {
				continue
			}
		}
		params = append(params, syntax.Param{Name: field.Name, Type: field.Type})
	}
	return params
}

func has(list []string, word string) bool {
	for _, item := range list {
		if item == word {
			return true
		}
	}
	return false
}
