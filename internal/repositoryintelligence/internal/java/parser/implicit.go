package parser

import (
	"strings"
	"unicode"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// addImplicitMembers adds the members that the compiler or Lombok writes
// and the source does not show:
//
//   - the accessor of every record component: record Order(String id) has id();
//   - Lombok getters and setters: @Data, @Value, @Getter, @Setter on the
//     class or on a single field;
//   - the Lombok builder: @Builder adds Order.OrderBuilder with one method
//     per field and build(), the static Order.builder() (or the name given
//     by builderMethodName), and toBuilder() with toBuilder = true;
//   - Lombok withers: @With adds withName(String name) for a field.
//
// They are marked Implicit. Without them, calls like order.getStatus() or
// Order.builder().id(x).build() lead nowhere, and a record never appears as
// the implementation of the interface it implements.
func addImplicitMembers(file *syntax.File) {
	count := len(file.Types) // builder types are appended while looping
	for i := 0; i < count; i++ {
		typ := &file.Types[i]

		for _, component := range typ.Components {
			addImplicitMethod(typ, syntax.Method{Name: component.Name, Kind: "method", Modifiers: []string{"public"}, ReturnType: component.Type})
		}

		properties := typ.Fields
		if typ.Kind == "record" {
			properties = typ.Components
		}
		classGetters := hasAnnotation(typ.Annotations, "Data", "Value", "Getter")
		classSetters := hasAnnotation(typ.Annotations, "Data", "Setter")
		classWithers := hasAnnotation(typ.Annotations, "With")
		for _, field := range properties {
			if classWithers || hasAnnotation(field.Annotations, "With") {
				addImplicitMethod(typ, syntax.Method{Name: "with" + capitalize(field.Name), Kind: "method", Modifiers: []string{"public"}, ReturnType: typ.Name, Parameters: field.Type + " " + field.Name})
			}
		}
		for _, field := range typ.Fields {
			if switchedOff(field, "Getter") {
				// @Getter(AccessLevel.NONE): no getter for this field
			} else if classGetters || hasAnnotation(field.Annotations, "Getter") {
				addImplicitMethod(typ, syntax.Method{Name: getterName(field), Kind: "method", Modifiers: []string{"public"}, ReturnType: field.Type})
			}
			if switchedOff(field, "Setter") {
				// @Setter(AccessLevel.NONE)
			} else if classSetters || hasAnnotation(field.Annotations, "Setter") {
				addImplicitMethod(typ, syntax.Method{Name: "set" + capitalize(field.Name), Kind: "method", Modifiers: []string{"public"}, ReturnType: "void", Parameters: field.Type + " " + field.Name})
			}
		}

		if hasAnnotation(typ.Annotations, "Builder", "SuperBuilder") {
			builder := typ.Name + "Builder"
			builderMethod := annotationValue(typ.Annotations, "builderMethodName")
			if builderMethod == "" {
				builderMethod = "builder"
			}
			addImplicitMethod(typ, syntax.Method{Name: builderMethod, Kind: "method", Modifiers: []string{"public", "static"}, ReturnType: builder})
			if annotationValue(typ.Annotations, "toBuilder") == "true" {
				addImplicitMethod(typ, syntax.Method{Name: "toBuilder", Kind: "method", Modifiers: []string{"public"}, ReturnType: builder})
			}
			builderType := syntax.Type{
				Name:          builder,
				QualifiedName: typ.QualifiedName + "." + builder,
				Kind:          "class",
				Modifiers:     []string{"public", "static"},
				Outer:         typ.QualifiedName,
				StartLine:     typ.StartLine,
				EndLine:       typ.StartLine,
				Implicit:      true,
			}
			for _, field := range properties {
				builderType.Methods = append(builderType.Methods, implicitMethod(builderType, syntax.Method{Name: field.Name, Kind: "method", Modifiers: []string{"public"}, ReturnType: builder, Parameters: field.Type + " " + field.Name}))
			}
			builderType.Methods = append(builderType.Methods, implicitMethod(builderType, syntax.Method{Name: "build", Kind: "method", Modifiers: []string{"public"}, ReturnType: typ.Name}))
			file.Types = append(file.Types, builderType)
			typ = &file.Types[i] // the append may have moved the slice
		}
	}
}

// addImplicitMethod adds a method unless the type declares one with that
// name itself.
func addImplicitMethod(typ *syntax.Type, method syntax.Method) {
	for _, existing := range typ.Methods {
		if existing.Name == method.Name {
			return
		}
	}
	typ.Methods = append(typ.Methods, implicitMethod(*typ, method))
}

// implicitMethod marks a method as written by the compiler or Lombok; it is
// placed at the first line of its type.
func implicitMethod(typ syntax.Type, method syntax.Method) syntax.Method {
	method.Implicit = true
	method.ParsedParams = syntax.ParseParams(method.Parameters)
	method.StartLine = typ.StartLine
	method.EndLine = typ.StartLine
	return method
}

// hasAnnotation reports whether one of the names is among the annotations,
// written simple or qualified (lombok.Data).
func hasAnnotation(annotations []syntax.Annotation, names ...string) bool {
	for _, annotation := range annotations {
		simple := annotation.Name[strings.LastIndex(annotation.Name, ".")+1:]
		for _, name := range names {
			if simple == name {
				return true
			}
		}
	}
	return false
}

// annotationValue returns the value of an annotation argument written as
// key = value, without quotes: builderMethodName = "hiddenBuilder" gives
// hiddenBuilder. It is "" when no annotation has the argument.
func annotationValue(annotations []syntax.Annotation, key string) string {
	for _, annotation := range annotations {
		for _, part := range lexical.SplitParameters(annotation.Arguments) {
			name, value, found := strings.Cut(part, "=")
			if found && strings.TrimSpace(name) == key {
				return strings.Trim(strings.TrimSpace(value), `"`)
			}
		}
	}
	return ""
}

// switchedOff is true for @Getter(AccessLevel.NONE) or @Setter(AccessLevel.NONE)
// on a field.
func switchedOff(field syntax.Field, annotation string) bool {
	for _, written := range field.Annotations {
		if written.Name[strings.LastIndex(written.Name, ".")+1:] == annotation && strings.Contains(written.Arguments, "NONE") {
			return true
		}
	}
	return false
}

// getterName is Lombok's getter name: isActive() for a boolean, getName()
// otherwise.
func getterName(field syntax.Field) string {
	if field.Type == "boolean" {
		return "is" + capitalize(field.Name)
	}
	return "get" + capitalize(field.Name)
}

func capitalize(name string) string {
	if name == "" {
		return name
	}
	runes := []rune(name)
	runes[0] = unicode.ToUpper(runes[0])
	return string(runes)
}

// recordComponents reads the components of a record header,
// "(@NotNull String id, List<Line> lines)".
func recordComponents(text string) []syntax.Field {
	var components []syntax.Field
	for _, param := range (syntax.Method{Parameters: text}).Params() {
		components = append(components, syntax.Field{Name: param.Name, Type: param.Type})
	}
	return components
}
