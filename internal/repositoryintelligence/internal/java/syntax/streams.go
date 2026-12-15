package syntax

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// elementSteps keep the elements of a stream or list as they are:
// orders.stream().filter(...).sorted(...) still holds orders.
var elementSteps = map[string]bool{
	"stream": true, "parallelStream": true, "getContent": true, "filter": true, "sorted": true,
	"distinct": true, "limit": true, "skip": true, "peek": true, "takeWhile": true, "dropWhile": true,
}

// WithoutElementSteps removes the calls at the end of an expression that
// keep its elements: orders.stream().filter(o -> o.open()) gives orders.
func WithoutElementSteps(expression string) string {
	for {
		receiver, name := lexical.SplitLastCall(expression)
		if receiver == "" || !elementSteps[name] {
			return expression
		}
		if name == "stream" && strings.TrimSpace(lexical.LastCallArguments(expression)) != "" {
			return expression // Arrays.stream(items) makes a stream; it is no step
		}
		expression = receiver
	}
}

// LambdaType marks a local that is the parameter of a lambda.
const LambdaType = "lambda"

// ElementMethods take a lambda whose parameter is one element of the
// receiver: Optional<X>.ifPresent(x -> ...), List<X>.forEach(x -> ...),
// Stream<X>.map(x -> ...).
var ElementMethods = map[string]bool{
	"ifPresent": true, "ifPresentOrElse": true, "map": true, "flatMap": true, "filter": true,
	"forEach": true, "anyMatch": true, "allMatch": true, "noneMatch": true, "peek": true,
	"mapToInt": true, "mapToLong": true, "mapToDouble": true, "mapToObj": true, "removeIf": true,
	"sorted": true, "min": true, "max": true, "takeWhile": true, "dropWhile": true,
}

// Containers hold elements of their first type argument.
var Containers = map[string]bool{
	"Optional": true, "List": true, "Set": true, "Collection": true, "Iterable": true, "Stream": true,
	"ArrayList": true, "LinkedList": true, "HashSet": true, "LinkedHashSet": true, "TreeSet": true,
	"Page": true, "Slice": true, "SortedSet": true, "Queue": true, "Deque": true,
}
