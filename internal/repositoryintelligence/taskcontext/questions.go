package taskcontext

import (
	"fmt"
	"strings"
)

// maxQuestionTargets is how many methods the questions name.
const maxQuestionTargets = 3

// Questions returns the end of a prepared context: the ri_ questions that
// fit the task, with their arguments, so the agent knows what one call can
// answer that would take many searches and reads. The targets are the
// methods of the context's types that the task names, e.g.
// "ProductApi.getByCode" for "Rename getByCode of ProductApi".
//
// Only the condition with the Repository Intelligence gets a prepared
// context, so the baseline is not changed by it.
func Questions(built TaskContext, task string) string {
	var text strings.Builder
	text.WriteString("Ask the Repository Intelligence (the ri_ tools) what this context does not show; " +
		"one call answers what would take many searches and reads:\n")
	methods := namedMethods(built, task)
	for _, target := range methods {
		fmt.Fprintf(&text, "- who calls %s, in every module and through interfaces and events: ri_trace {\"target\": %q, \"callers\": 2}\n", target, target)
		fmt.Fprintf(&text, "- which tests reach %s, for the tester: ri_tests {\"target\": %q}\n", target, target)
	}
	for _, target := range namedTypes(built, task, methods) {
		fmt.Fprintf(&text, "- which types and tests use %s, the files to update when it moves or changes: ri_trace {\"target\": %q}\n", target, target)
	}
	text.WriteString("- which modules the change touches, and which types each module may use from the others: ri_modules {\"detail\": \"full\"}\n")
	text.WriteString("- which architecture rules are broken now: ri_violations {}\n")
	return text.String()
}

// namedMethods returns "Type.method" for the methods the task names, in the
// order of the context, at most maxQuestionTargets. A method counts when the
// task names both its type and its name ("getByCode of ProductApi"). Only
// when the task names no such pair, every method whose name the task names
// counts.
//
// The questions steer the agent: in a pilot run, a question about another
// type's method with the same name (ProductService.getByCode) made the
// manager rename that method too, which the task did not ask for.
func namedMethods(built TaskContext, task string) []string {
	words := map[string]bool{}
	for _, word := range identifiers(task) {
		words[word] = true
	}
	if targets := matchingMethods(built, words, true); len(targets) > 0 {
		return targets
	}
	return matchingMethods(built, words, false)
}

// namedTypes returns the simple names of the context's types that the task
// names, at most maxQuestionTargets, without the types a method question is
// already about. In the D2 pilot (move ProductApi and ProductDto), the task
// named no method, so there was no question at all, and the manager's own
// ri_trace on the types found nothing.
func namedTypes(built TaskContext, task string, methods []string) []string {
	words := map[string]bool{}
	for _, word := range identifiers(task) {
		words[word] = true
	}
	asked := map[string]bool{}
	for _, method := range methods {
		asked[method[:strings.Index(method, ".")]] = true
	}
	var targets []string
	for _, typ := range built.Types {
		simple := typ.Name[strings.LastIndex(typ.Name, ".")+1:]
		if !words[simple] || asked[simple] || len(targets) == maxQuestionTargets {
			continue
		}
		asked[simple] = true
		targets = append(targets, simple)
	}
	return targets
}

// matchingMethods returns "Type.method" for the methods whose name is one
// of the words, and, when typeNamed is set, whose type's name too.
func matchingMethods(built TaskContext, words map[string]bool, typeNamed bool) []string {
	var targets []string
	seen := map[string]bool{}
	for _, typ := range built.Types {
		simple := typ.Name[strings.LastIndex(typ.Name, ".")+1:]
		if typeNamed && !words[simple] {
			continue
		}
		for _, method := range typ.Methods {
			target := simple + "." + method.Name
			// A constructor has the type's name, which the task names for
			// the type, not for the constructor.
			isConstructor := method.Kind == "constructor" || method.Name == simple
			if isConstructor || !words[method.Name] || seen[target] || len(targets) == maxQuestionTargets {
				continue
			}
			seen[target] = true
			targets = append(targets, target)
		}
	}
	return targets
}

// identifiers returns the words of a text that can be Java or Go names.
func identifiers(text string) []string {
	return strings.FieldsFunc(text, func(c rune) bool {
		isLetter := (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '_'
		isDigit := c >= '0' && c <= '9'
		return !isLetter && !isDigit
	})
}
