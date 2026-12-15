package callgraph

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// valueTypes are library types that no project class extends: an argument
// of another type can never be passed where one of them is expected.
var valueTypes = map[string]bool{
	"int": true, "long": true, "short": true, "byte": true, "char": true, "boolean": true, "double": true, "float": true,
	"Integer": true, "Long": true, "Short": true, "Byte": true, "Character": true, "Boolean": true, "Double": true, "Float": true,
	"String": true, "UUID": true, "BigDecimal": true, "BigInteger": true, "Class": true, "Optional": true,
	"LocalDate": true, "LocalDateTime": true, "LocalTime": true, "Instant": true, "OffsetDateTime": true,
	"ZonedDateTime": true, "Duration": true, "Period": true,
}

// collectionTypes are the JDK collections; one of them fits another only
// as the table below says.
var collectionTypes = map[string]bool{
	"List": true, "ArrayList": true, "LinkedList": true, "Set": true, "HashSet": true, "LinkedHashSet": true,
	"TreeSet": true, "SortedSet": true, "Collection": true, "Iterable": true,
	"Map": true, "HashMap": true, "LinkedHashMap": true, "TreeMap": true, "SortedMap": true,
}

// widerTypes lists, for a library type, the other types a value of it can
// be passed as, by widening and boxing: an int fits a long or an Integer.
var widerTypes = map[string][]string{
	"int":            {"long", "float", "double", "Integer", "Number", "Comparable", "Serializable"},
	"long":           {"float", "double", "Long", "Number", "Comparable", "Serializable"},
	"short":          {"int", "long", "float", "double", "Short", "Number"},
	"byte":           {"short", "int", "long", "float", "double", "Byte", "Number"},
	"char":           {"int", "long", "float", "double", "Character", "Comparable", "Serializable"},
	"float":          {"double", "Float", "Number"},
	"double":         {"Double", "Number", "Comparable", "Serializable"},
	"boolean":        {"Boolean", "Serializable"},
	"Integer":        {"int", "long", "float", "double", "Number", "Comparable", "Serializable"},
	"Long":           {"long", "float", "double", "Number", "Comparable", "Serializable"},
	"Double":         {"double", "Number", "Comparable", "Serializable"},
	"Boolean":        {"boolean", "Serializable"},
	"String":         {"CharSequence", "Comparable", "Serializable"},
	"BigDecimal":     {"Number", "Comparable", "Serializable"},
	"BigInteger":     {"Number", "Comparable", "Serializable"},
	"UUID":           {"Comparable", "Serializable"},
	"Class":          {"Type", "GenericDeclaration", "AnnotatedElement", "Serializable"},
	"LocalDate":      {"Temporal", "TemporalAdjuster", "TemporalAccessor", "ChronoLocalDate", "Comparable", "Serializable"},
	"LocalDateTime":  {"Temporal", "TemporalAdjuster", "TemporalAccessor", "ChronoLocalDateTime", "Comparable", "Serializable"},
	"LocalTime":      {"Temporal", "TemporalAdjuster", "TemporalAccessor", "Comparable", "Serializable"},
	"Instant":        {"Temporal", "TemporalAdjuster", "TemporalAccessor", "Comparable", "Serializable"},
	"OffsetDateTime": {"Temporal", "TemporalAdjuster", "TemporalAccessor", "Comparable", "Serializable"},
	"ZonedDateTime":  {"Temporal", "TemporalAccessor", "ChronoZonedDateTime", "Comparable", "Serializable"},
	"Duration":       {"TemporalAmount", "Comparable", "Serializable"},
	"Period":         {"TemporalAmount", "ChronoPeriod", "Serializable"},
	"List":           {"Collection", "Iterable"},
	"ArrayList":      {"List", "Collection", "Iterable"},
	"LinkedList":     {"List", "Collection", "Iterable"},
	"Set":            {"Collection", "Iterable"},
	"HashSet":        {"Set", "Collection", "Iterable"},
	"LinkedHashSet":  {"Set", "Collection", "Iterable"},
	"TreeSet":        {"Set", "SortedSet", "Collection", "Iterable"},
	"HashMap":        {"Map"},
	"LinkedHashMap":  {"Map", "HashMap"},
	"TreeMap":        {"Map", "SortedMap"},
}

// argumentFits is false only when the argument surely cannot be passed to
// the parameter of method (declared in typeName). Anything not known
// fits, so an overload is never ruled out by a guess.
func (g *CallGraph) argumentFits(typeName string, method syntax.Method, param syntax.Param, callerType string, caller syntax.Method, argument string, line int) bool {
	argument = strings.TrimSpace(argument)
	paramSimple := simpleTypeName(param.Type)
	if paramSimple == "Object" || has(method.TypeParameters, paramSimple) || has(g.types[typeName].typ.TypeParameters, paramSimple) {
		return true // takes anything
	}
	paramProject := g.ResolveType(typeName, param.Type)

	// A lambda or a method reference fits only a functional interface.
	if isLambdaOrReference(argument) {
		if paramProject != "" {
			return g.types[paramProject].typ.Kind == "interface"
		}
		return !valueTypes[paramSimple] && !collectionTypes[paramSimple]
	}
	if argument == "null" {
		return !isPrimitive(paramSimple)
	}

	// An array fits only an array or varargs parameter of its elements:
	// allocate(ratios) with int[] ratios reaches allocate(int...), not
	// allocate(int).
	if written, context := g.genericTypeOf(callerType, caller, argument, line, 0); strings.HasSuffix(written, "[]") {
		paramText := strings.TrimSpace(param.Type)
		if !strings.HasSuffix(paramText, "...") && !strings.HasSuffix(paramText, "[]") {
			return false
		}
		element := strings.TrimSuffix(written, "[]")
		if project := g.ResolveType(context, element); project != "" {
			return paramProject == "" || has(g.TypeAndSupertypes(project), paramProject)
		}
		return paramProject == "" && libraryFits(simpleTypeName(element), paramSimple)
	}

	if project := g.argumentType(callerType, caller, argument, line); project != "" && project != stringType {
		if paramProject != "" {
			return has(g.TypeAndSupertypes(project), paramProject)
		}
		return !valueTypes[paramSimple] && !collectionTypes[paramSimple]
	}

	library := g.libraryArgumentType(callerType, caller, argument, line)
	if library == "" {
		return true
	}
	if paramProject != "" {
		return false // a JDK value is never of a project type
	}
	return libraryFits(library, paramSimple)
}

// libraryFits says whether a value of the library type argument can be
// passed as the library type param. Pairs the tables do not know fit.
func libraryFits(argument, param string) bool {
	if argument == param || has(widerTypes[argument], param) {
		return true
	}
	if valueTypes[argument] {
		return false // a final JDK type is only itself and the types listed above
	}
	known := func(name string) bool { return valueTypes[name] || collectionTypes[name] }
	if known(argument) && known(param) {
		return false
	}
	return true
}

// isPrimitive is true for the primitive types, which null never fits.
func isPrimitive(name string) bool {
	switch name {
	case "int", "long", "short", "byte", "char", "boolean", "double", "float":
		return true
	}
	return false
}

// libraryArgumentType returns the simple name of a library type an
// argument has: "String" for "abc", "int" for 3, "long" for 3L, "boolean"
// for true, "UUID" for a variable written as UUID id. It is "" when the
// type is not known or not in the tables above.
func (g *CallGraph) libraryArgumentType(callerType string, caller syntax.Method, argument string, line int) string {
	switch {
	case strings.HasPrefix(argument, `"`):
		return "String"
	case strings.HasPrefix(argument, "'"):
		return "char"
	case argument == "true" || argument == "false":
		return "boolean"
	case strings.HasSuffix(argument, ".class"):
		return "Class"
	case ternaryBranch(argument) != "":
		return g.libraryArgumentType(callerType, caller, ternaryBranch(argument), line)
	case argument != "" && (argument[0] >= '0' && argument[0] <= '9' || argument[0] == '-' && len(argument) > 1 && argument[1] >= '0' && argument[1] <= '9'):
		return numberType(argument)
	}
	written, _ := g.genericTypeOf(callerType, caller, argument, line, 0)
	if owner, name, ok := g.constantReference(callerType, argument); ok && written == "" {
		written, _ = g.fieldType(owner, name) // Limits.MAX_SIZE
	}
	if written == "" || g.ResolveType(callerType, written) != "" {
		return ""
	}
	// Only types the tables know: an Object or a type variable T may hold
	// anything.
	if simple := simpleTypeName(written); valueTypes[simple] || collectionTypes[simple] {
		return simple
	}
	return ""
}

// numberType returns the type of a number literal: 3 is an int, 3L a long,
// 1.5 a double, 1.5f a float.
func numberType(literal string) string {
	lower := strings.ToLower(literal)
	switch {
	case strings.HasSuffix(lower, "l"):
		return "long"
	case strings.HasSuffix(lower, "f") && !strings.HasPrefix(lower, "0x"):
		return "float"
	case strings.ContainsAny(lower, ".e") && !strings.HasPrefix(lower, "0x"), strings.HasSuffix(lower, "d"):
		return "double"
	}
	return "int"
}

// simpleTypeName returns a type without package, type arguments and
// varargs: "java.util.List<Order>" gives "List", "String..." gives "String".
func simpleTypeName(typeText string) string {
	name := lexical.BaseTypeName(typeText)
	return name[strings.LastIndex(name, ".")+1:]
}

// isLambdaOrReference is true when the whole argument is a lambda, x -> ...
// or (a, b) -> ..., or a method reference, Order::total; not when a lambda
// is only somewhere inside it: new Command(id, x -> x.total()).
func isLambdaOrReference(argument string) bool {
	if arrow := strings.Index(argument, "->"); arrow != -1 {
		parameters := strings.TrimSpace(argument[:arrow])
		if strings.HasPrefix(parameters, "(") && strings.HasSuffix(parameters, ")") {
			parameters = parameters[1 : len(parameters)-1]
			return !strings.ContainsAny(parameters, "()")
		}
		return lexical.IsIdentifier(parameters) && !strings.ContainsAny(parameters, ". ")
	}
	if left, right, found := strings.Cut(argument, "::"); found {
		return !strings.ContainsAny(left, "( ") && lexical.IsIdentifier(strings.TrimSpace(right))
	}
	return false
}
