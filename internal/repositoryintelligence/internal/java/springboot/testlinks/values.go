package testlinks

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/springboot/expressions"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// maxValues limits how many values one expression can have; a loop over a
// list of paths gives several.
const maxValues = 50

// valuesOf returns the values a string expression of test code can have.
// String literals, constants, local variables, the elements of a loop over
// a literal list and the arguments of the call that entered a helper are
// followed; anything else is "{}", a value only known when the test runs:
//
//	BASE + "/" + id + "/payment"      -> "/api/orders/{}/payment"
//	for (var path : List.of("/a", "/b")) post(url + path)
//	                                  -> "/x/a", "/x/b"
func (f *testFinder) valuesOf(context *callContext, expression string, depth int) []string {
	if depth > expressions.MaxValueDepth || strings.TrimSpace(expression) == "" {
		return []string{"{}"}
	}
	values := []string{""}
	for _, part := range expressions.SplitConcatenation(expression) {
		partValues := f.partValues(context, strings.TrimSpace(part), depth)
		if len(partValues) == 0 {
			partValues = []string{"{}"}
		}
		var combined []string
		for _, value := range values {
			for _, partValue := range partValues {
				if len(combined) < maxValues {
					combined = append(combined, value+partValue)
				}
			}
		}
		values = combined
	}
	return values
}

// partValues returns the values of one part of a concatenation.
func (f *testFinder) partValues(context *callContext, part string, depth int) []string {
	if strings.HasPrefix(part, `"`) && strings.HasSuffix(part, `"`) && len(part) >= 2 {
		return []string{part[1 : len(part)-1]}
	}
	if strings.HasPrefix(part, "(") && strings.HasSuffix(part, ")") {
		return f.valuesOf(context, part[1:len(part)-1], depth+1)
	}
	if argument, bound := context.bindings[part]; bound {
		return f.valuesOf(argument.context, argument.text, depth+1)
	}
	if local, found := lastLocal(context.method, part); found && local.Initializer != "" {
		if local.ForEach {
			return f.elementValues(context, local.Initializer, depth+1)
		}
		return f.valuesOf(context, local.Initializer, depth+1)
	}
	if value, owner, found := expressions.ConstantValue(f.graph, context.typeName, part); found {
		return f.valuesOf(&callContext{typeName: owner}, value, depth+1)
	}
	return nil
}

// elementValues returns the values of the elements of a list written in
// the code: List.of("/a", "/b"), Set.of, Arrays.asList, Stream.of, or an
// array {"/a", "/b"}; also through a variable that holds one.
func (f *testFinder) elementValues(context *callContext, expression string, depth int) []string {
	expression = strings.TrimSpace(expression)
	if depth > expressions.MaxValueDepth {
		return nil
	}
	inner := ""
	for _, prefix := range []string{"List.of(", "Set.of(", "Arrays.asList(", "Stream.of(", "java.util.List.of(", "java.util.Set.of("} {
		if strings.HasPrefix(expression, prefix) && strings.HasSuffix(expression, ")") {
			inner = expression[len(prefix) : len(expression)-1]
		}
	}
	if open := strings.Index(expression, "{"); inner == "" && open != -1 && strings.HasSuffix(expression, "}") &&
		(open == 0 || strings.HasPrefix(expression, "new ")) {
		inner = expression[open+1 : len(expression)-1] // {"/a", "/b"} or new String[]{"/a", "/b"}
	}
	if inner != "" {
		var values []string
		for _, element := range expressions.SplitArguments(inner) {
			for _, value := range f.valuesOf(context, element, depth+1) {
				if len(values) < maxValues {
					values = append(values, value)
				}
			}
		}
		return values
	}
	if local, found := lastLocal(context.method, expression); found && local.Initializer != "" && !local.ForEach {
		return f.elementValues(context, local.Initializer, depth+1)
	}
	if value, owner, found := expressions.ConstantValue(f.graph, context.typeName, expression); found {
		return f.elementValues(&callContext{typeName: owner}, value, depth+1)
	}
	return nil
}

// lastLocal returns the last local variable of a method with the name.
func lastLocal(method syntax.Method, name string) (syntax.Field, bool) {
	for i := len(method.Locals) - 1; i >= 0; i-- {
		if method.Locals[i].Name == name {
			return method.Locals[i], true
		}
	}
	return syntax.Field{}, false
}
