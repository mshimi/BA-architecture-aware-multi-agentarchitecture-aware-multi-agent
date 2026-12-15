package callgraph

import (
	"fmt"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// lambdaParameterType infers the type of a lambda parameter from the call
// the lambda is passed to (see recordLambdaParameters).
func (g *CallGraph) lambdaParameterType(typeName string, method syntax.Method, local syntax.Field) string {
	key := fmt.Sprintf("%s@%d:%s@%d", typeName, method.StartLine, local.Name, local.Offset)
	g.lambdaMutex.Lock()
	known, done := g.lambdaTypes[key]
	if !done {
		g.lambdaTypes[key] = "" // while it is worked out: no type, and no loop
	}
	g.lambdaMutex.Unlock()
	if done {
		return known
	}

	found := g.elementLambdaType(typeName, method, local)
	if found == "" {
		found = g.outerElementType(typeName, method, local)
	}
	if found == "" {
		found = g.functionalParameterType(typeName, method, local)
	}

	g.lambdaMutex.Lock()
	g.lambdaTypes[key] = found
	g.lambdaMutex.Unlock()
	return found
}

// elementHelpers build a comparator or a collector from a lambda on one
// element; the call around them says which elements:
// orders.stream().sorted(Comparator.comparing(o -> o.date())) and
// orders.stream().collect(Collectors.toMap(o -> o.id(), o -> o)).
var elementHelpers = map[string]bool{
	"comparing": true, "comparingInt": true, "comparingLong": true, "comparingDouble": true,
	"thenComparing": true, "thenComparingInt": true, "thenComparingLong": true, "thenComparingDouble": true,
	"toMap": true, "groupingBy": true, "partitioningBy": true, "mapping": true, "filtering": true,
	"summingInt": true, "summingLong": true, "summingDouble": true, "averagingInt": true,
	"averagingLong": true, "averagingDouble": true, "toUnmodifiableMap": true,
}

// elementUsers take a comparator or collector for their elements.
var elementUsers = map[string]bool{"sorted": true, "sort": true, "min": true, "max": true, "collect": true}

// outerElementType is the type of a lambda parameter of a comparator or
// collector, the element of the stream or list it is used on.
func (g *CallGraph) outerElementType(typeName string, method syntax.Method, local syntax.Field) string {
	if !elementHelpers[local.LambdaOf] || !elementUsers[local.OuterOf] || local.OuterReceiver == "" {
		return ""
	}
	elements := syntax.WithoutElementSteps(local.OuterReceiver)
	if mapped := g.mappedElementType(typeName, method, elements, local.Line); mapped != "" {
		return mapped
	}
	return g.elementTypeOf(typeName, method, elements, local.Line)
}

// elementLambdaType is the type of a lambda parameter that is one element
// of the receiver: o in orders.stream().map(o -> o.total()).
func (g *CallGraph) elementLambdaType(typeName string, method syntax.Method, local syntax.Field) string {
	if !syntax.ElementMethods[local.LambdaOf] || local.Initializer == "" {
		return ""
	}
	receiver := syntax.WithoutElementSteps(local.Initializer)
	if mapped := g.mappedElementType(typeName, method, receiver, local.Line); mapped != "" {
		return mapped
	}

	text, context := g.genericTypeOf(typeName, method, receiver, local.Line, 0)
	base, arguments := splitTypeArguments(text)
	base = base[strings.LastIndex(base, ".")+1:]
	switch {
	case (base == "Map" || base == "HashMap" || base == "LinkedHashMap" || base == "TreeMap") && local.LambdaOf == "forEach" && len(arguments) == 2:
		return g.ResolveType(context, arguments[min(local.LambdaIndex, 1)])
	case syntax.Containers[base] && len(arguments) >= 1:
		return g.ResolveType(context, arguments[0])
	}
	return ""
}

// functionalParameters gives, for the functional interfaces of
// java.util.function, which type argument each lambda parameter has:
// BiFunction<A, B, R> takes (a, b) -> ..., BinaryOperator<T> takes (t, t).
var functionalParameters = map[string][]int{
	"Consumer": {0}, "Function": {0}, "Predicate": {0}, "UnaryOperator": {0}, "ToIntFunction": {0},
	"ToLongFunction": {0}, "ToDoubleFunction": {0},
	"BiConsumer": {0, 1}, "BiFunction": {0, 1}, "BiPredicate": {0, 1}, "BinaryOperator": {0, 0},
}

// functionalParameterType is the type of a lambda parameter for a lambda
// passed to a project method: in tickets.edit(id, ticket -> ...) with
// edit(UUID id, Consumer<Ticket> change), ticket is a Ticket. The
// parameter may also be a functional interface of the project; then its
// one method says the types.
func (g *CallGraph) functionalParameterType(typeName string, method syntax.Method, local syntax.Field) string {
	call := syntax.Call{Kind: syntax.CallMethod, Name: local.LambdaOf, Line: local.Line}
	switch {
	case local.Initializer == "":
		// edit(id, ticket -> ...): a method of the own class
	case lexical.IsIdentifier(local.Initializer) && !strings.ContainsAny(local.Initializer, ".()"):
		call.Receiver = local.Initializer
	default:
		call.Receiver = syntax.ChainedReceiver
		call.Chain = local.Initializer
	}
	target, found := g.Resolve(typeName, method, call)
	if !found || !target.Declared {
		return ""
	}

	for _, candidate := range g.MethodsNamed(target.Type, target.Method) {
		params := candidate.Params()
		if local.LambdaArgument >= len(params) {
			continue
		}
		written := params[local.LambdaArgument].Type
		base, arguments := splitTypeArguments(written)
		base = base[strings.LastIndex(base, ".")+1:]

		if places, known := functionalParameters[base]; known {
			if local.LambdaIndex < len(places) && places[local.LambdaIndex] < len(arguments) {
				argument := strings.TrimSpace(arguments[places[local.LambdaIndex]])
				argument = strings.TrimPrefix(strings.TrimPrefix(argument, "? super "), "? extends ")
				if resolved := g.ResolveType(target.Type, argument); resolved != "" {
					return resolved
				}
				if resolved := g.typeArgumentOf(typeName, method, local, target.Type, argument); resolved != "" {
					return resolved
				}
				if has(candidate.TypeParameters, argument) {
					if resolved := g.methodTypeFromArguments(typeName, method, local, candidate, argument); resolved != "" {
						return resolved
					}
				}
			}
			continue
		}
		// A functional interface of the project: the parameters of its
		// only method.
		if functional := g.ResolveType(target.Type, written); functional != "" {
			methods := g.types[functional].typ.Methods
			if len(methods) == 1 {
				lambdaParams := methods[0].Params()
				if local.LambdaIndex < len(lambdaParams) {
					if resolved := g.ResolveType(functional, lambdaParams[local.LambdaIndex].Type); resolved != "" {
						return resolved
					}
				}
			}
		}
	}
	return ""
}

// mappedElementType returns the type of the elements after a map step,
// when the step says it: orders.stream().map(Order::customer) holds what
// customer() returns, and so does map(o -> o.customer()). It is "" for
// anything else. The lambda's parameter is not looked up as a local
// variable, so map(x -> x.a()).map(x -> x.b()) cannot go round in a circle:
// x is an element of what comes before the map.
func (g *CallGraph) mappedElementType(typeName string, method syntax.Method, expression string, line int) string {
	receiverText, name := lexical.SplitLastCall(expression)
	if name != "map" {
		return ""
	}
	argument := strings.TrimSpace(lexical.LastCallArguments(expression))

	// map(Order::customer)
	if left, right, found := strings.Cut(argument, "::"); found && isTypeName(left) {
		owner := g.ResolveType(typeName, left)
		if owner == "" {
			return ""
		}
		returnType, declaringType := g.returnTypeOf(owner, strings.TrimSpace(right))
		return g.ResolveType(declaringType, returnType)
	}

	// map(o -> o.customer()), with one call in the body.
	parameter, body, found := strings.Cut(argument, "->")
	parameter = strings.Trim(strings.TrimSpace(parameter), "()")
	body = strings.TrimSpace(body)
	if !found || !lexical.IsIdentifier(parameter) || !strings.HasPrefix(body, parameter+".") {
		return ""
	}
	elements := syntax.WithoutElementSteps(receiverText)
	element := g.mappedElementType(typeName, method, elements, line)
	if element == "" {
		element = g.elementTypeOf(typeName, method, elements, line)
	}
	if element == "" {
		return ""
	}
	return g.chainFrom(parameter, element, body, 0)
}

// chainFrom returns the type of a chain of calls that starts at a lambda
// parameter of a known type: o.customer().address() with o an Order. The
// parameter is not looked up as a local variable (see mappedElementType).
func (g *CallGraph) chainFrom(parameter, parameterType, expression string, depth int) string {
	expression = strings.TrimSpace(expression)
	if expression == parameter {
		return parameterType
	}
	receiverText, name := lexical.SplitLastCall(expression)
	if name == "" || receiverText == "" || depth > maxChainLength {
		return ""
	}
	receiver := g.chainFrom(parameter, parameterType, receiverText, depth+1)
	if receiver == "" {
		return ""
	}
	returnType, declaringType := g.returnTypeOf(receiver, name)
	return g.ResolveType(declaringType, returnType)
}

// methodTypeFromArguments resolves a type parameter of a generic method
// through its other arguments: in countsOf(cache.cities(), d -> ...) with
// <T> long countsOf(List<T> items, Predicate<T> filter), T is the element
// of cache.cities().
func (g *CallGraph) methodTypeFromArguments(typeName string, method syntax.Method, local syntax.Field, called syntax.Method, parameter string) string {
	arguments := callArguments(method, local)
	for i, param := range called.Params() {
		if i == local.LambdaArgument || i >= len(arguments) || arguments[i] == "" {
			continue
		}
		written := strings.TrimSpace(param.Type)
		base, typeArguments := splitTypeArguments(written)
		switch {
		case written == parameter:
			if found := g.argumentType(typeName, method, arguments[i], local.Line); found != "" && found != stringType {
				return found
			}
		case syntax.Containers[base[strings.LastIndex(base, ".")+1:]] && len(typeArguments) == 1 && strings.TrimSpace(typeArguments[0]) == parameter:
			if found := g.elementTypeOf(typeName, method, arguments[i], local.Line); found != "" {
				return found
			}
		}
	}
	return ""
}

// callArguments returns the arguments of the call a lambda is passed to:
// the nearest call with that name on or before the lambda's line.
func callArguments(method syntax.Method, local syntax.Field) []string {
	var best *syntax.Call
	for i := range method.Calls {
		call := &method.Calls[i]
		if call.Name == local.LambdaOf && call.Line <= local.Line && (best == nil || call.Line >= best.Line) {
			best = call
		}
	}
	if best == nil {
		return nil
	}
	return best.Arguments
}

// typeArgumentOf resolves a type parameter of the called type through the
// type the receiver is written with: in result.fold(s -> ...) with
// Result<Session, Problem> result and fold(Function<S, R> onSuccess) in
// interface Result<S, F>, S is Session.
func (g *CallGraph) typeArgumentOf(typeName string, method syntax.Method, local syntax.Field, calledType, parameter string) string {
	place := -1
	for i, name := range g.types[calledType].typ.TypeParameters {
		if name == parameter {
			place = i
		}
	}
	if place == -1 || local.Initializer == "" {
		return ""
	}
	written, context := g.genericTypeOf(typeName, method, local.Initializer, local.Line, 0)
	_, arguments := splitTypeArguments(written)
	if place >= len(arguments) {
		return ""
	}
	return g.ResolveType(context, arguments[place])
}

// elementTypeOf returns the type of one element of a container
// expression: List<Order> orders gives Order.
func (g *CallGraph) elementTypeOf(typeName string, method syntax.Method, expression string, line int) string {
	text, context := g.genericTypeOf(typeName, method, expression, line, 0)
	if strings.HasSuffix(text, "[]") {
		return g.ResolveType(context, strings.TrimSuffix(text, "[]")) // an array
	}
	base, arguments := splitTypeArguments(text)
	if syntax.Containers[base[strings.LastIndex(base, ".")+1:]] && len(arguments) >= 1 {
		return g.ResolveType(context, arguments[0])
	}
	return ""
}

// genericTypeOf returns the type of an expression as written, with its
// type arguments ("List<Order>"), and the type the text must be resolved
// in. It knows variables, fields, parameters and the return types of
// project methods.
func (g *CallGraph) genericTypeOf(typeName string, method syntax.Method, expression string, line, depth int) (string, string) {
	if sameNameOnLine(method, line) {
		return g.genericTypeOfOnce(typeName, method, expression, line, depth)
	}
	key := fmt.Sprintf("%s@%d|%d|%s", typeName, method.StartLine, line, expression)
	g.memoMutex.Lock()
	known, done := g.written[key]
	if !done {
		g.written[key] = [2]string{} // while it is worked out: unknown, and no loop
	}
	g.memoMutex.Unlock()
	if done {
		return known[0], known[1]
	}
	text, context := g.genericTypeOfOnce(typeName, method, expression, line, depth)
	g.memoMutex.Lock()
	g.written[key] = [2]string{text, context}
	g.memoMutex.Unlock()
	return text, context
}

// genericTypeOfOnce is genericTypeOf without the memo.
func (g *CallGraph) genericTypeOfOnce(typeName string, method syntax.Method, expression string, line, depth int) (string, string) {
	expression = strings.TrimPrefix(strings.TrimSpace(expression), "this.")
	if depth > maxChainLength || expression == "" {
		return "", ""
	}
	if strings.HasSuffix(expression, ")") {
		receiverText, name := lexical.SplitLastCall(expression)
		if name == "" {
			return "", ""
		}
		if text, context := g.factoryType(typeName, method, receiverText, name, expression, line, depth); text != "" {
			return text, context // Optional.ofNullable(logo), List.of(a, b), Arrays.stream(items)
		}
		var receiver string
		switch {
		case receiverText == "" || receiverText == "this":
			receiver = typeName
		case strings.HasSuffix(receiverText, ")"):
			receiver = g.inferType(typeName, method, receiverText, line, depth+1)
		default:
			receiver = g.receiverType(typeName, method, syntax.Call{Kind: syntax.CallMethod, Receiver: strings.TrimPrefix(receiverText, "this."), Name: name, Line: line})
		}
		if receiver != "" {
			return g.returnTypeOfCall(receiver, name, expression, typeName, method, line)
		}
		// A library type: the generic methods of maps, lists, streams and
		// Optional are known.
		if receiverText != "" && receiverText != "this" {
			written, context := g.genericTypeOf(typeName, method, receiverText, line, depth+1)
			if text := libraryReturnType(written, name); text != "" {
				return text, context
			}
		}
		return "", ""
	}

	for _, param := range method.Params() {
		if param.Name == expression {
			return param.Type, typeName
		}
	}
	if local, found := localBefore(method, expression, line, 0); found && local.Type != syntax.LambdaType {
		if local.Type != "var" {
			return local.Type, typeName
		}
		if !local.ForEach && local.Initializer != "" {
			// var found = products.findById(id): the type of what it is
			// set to, Optional<Product>.
			return g.genericTypeOf(typeName, method, local.Initializer, local.Line, depth+1)
		}
		return "", ""
	}
	return g.fieldType(typeName, expression)
}

// mapTypes hold values of their second type argument under keys of the first.
var mapTypes = map[string]bool{
	"Map": true, "HashMap": true, "LinkedHashMap": true, "TreeMap": true, "SortedMap": true,
	"NavigableMap": true, "ConcurrentHashMap": true, "ConcurrentMap": true, "EnumMap": true,
}

// libraryReturnType returns what a generic method of a JDK collection
// returns, as written: get on a Map<String, Order> gives "Order", values
// gives "Collection<Order>", and stream on a List<Order> gives
// "Stream<Order>". It is "" for other methods.
func libraryReturnType(written, name string) string {
	base, arguments := splitTypeArguments(written)
	simple := base[strings.LastIndex(base, ".")+1:]
	switch {
	case mapTypes[simple] && len(arguments) == 2:
		switch name {
		case "get", "getOrDefault", "computeIfAbsent", "computeIfPresent", "remove", "put", "merge", "putIfAbsent":
			return arguments[1]
		case "values":
			return "Collection<" + arguments[1] + ">"
		case "keySet":
			return "Set<" + arguments[0] + ">"
		}
	case syntax.Containers[simple] && len(arguments) >= 1:
		element := arguments[0]
		switch name {
		case "stream", "parallelStream":
			return "Stream<" + element + ">"
		case "filter", "sorted", "distinct", "limit", "skip", "peek", "takeWhile", "dropWhile", "subList":
			return written
		case "toList":
			return "List<" + element + ">"
		case "findFirst", "findAny", "min", "max":
			return "Optional<" + element + ">"
		case "get", "getFirst", "getLast", "orElseThrow", "orElse", "orElseGet", "removeFirst", "removeLast":
			return element
		}
	}
	return ""
}

// factoryType returns the type the JDK's static factories make, as written:
// Optional.ofNullable(logo) with an Image logo gives "Optional<Image>",
// List.of(a, b) a list, Arrays.stream(items) a stream of the array's
// elements, and Status.values() of an enum "Status[]".
func (g *CallGraph) factoryType(typeName string, method syntax.Method, receiverText, name, expression string, line, depth int) (string, string) {
	owner := receiverText[strings.LastIndex(receiverText, ".")+1:]
	first := firstArgument(lexical.LastCallArguments(expression))
	switch {
	case owner == "Optional" && (name == "of" || name == "ofNullable"),
		(owner == "List" || owner == "Set" || owner == "Stream") && name == "of":
		if element, context := g.writtenTypeOfArgument(typeName, method, first, line, depth); element != "" {
			return owner + "<" + element + ">", context
		}
	case owner == "Arrays" && (name == "stream" || name == "asList"):
		array, context := g.writtenTypeOfArgument(typeName, method, first, line, depth)
		if strings.HasSuffix(array, "[]") {
			container := "Stream"
			if name == "asList" {
				container = "List"
			}
			return container + "<" + strings.TrimSuffix(array, "[]") + ">", context
		}
	case valueTypes[owner] && !isPrimitive(owner) && (receiverText == owner || strings.HasSuffix(receiverText, "."+owner)) && owner != "Optional":
		// BigDecimal.valueOf(x), UUID.randomUUID(), LocalDate.of(...): a
		// static method of a JDK value type makes one.
		return owner, typeName
	case name == "values" && first == "" && receiverText != "":
		enum := g.ResolveType(typeName, receiverText)
		if enum != "" && g.types[enum].typ.Kind == "enum" && len(g.MethodsNamed(enum, "values")) == 0 {
			return enum + "[]", enum
		}
	}
	return "", ""
}

// returnTypeOfCall is returnTypeOf for one call: of overloads with
// different return types, the one the arguments choose.
func (g *CallGraph) returnTypeOfCall(receiver, name, callText, callerType string, caller syntax.Method, line int) (string, string) {
	for _, candidate := range g.TypeAndSupertypes(receiver) {
		methods := g.MethodsNamed(candidate, name)
		if len(methods) == 0 {
			continue
		}
		chosen := methods[0]
		if len(methods) > 1 {
			call := syntax.Call{Kind: syntax.CallMethod, Name: name, Line: line, Arguments: lexical.SplitParameters(lexical.LastCallArguments(callText))}
			if startLine := g.SelectOverload(candidate, name, callerType, caller, call); startLine != 0 {
				for _, method := range methods {
					if method.StartLine == startLine {
						chosen = method
					}
				}
			}
		}
		return g.withTypeArguments(receiver, candidate, chosen.ReturnType)
	}
	return g.returnTypeOf(receiver, name)
}

// splitTypeArguments splits "Map<String, List<Item>>" into "Map" and
// [String List<Item>].
func splitTypeArguments(text string) (string, []string) {
	text = strings.TrimSpace(text)
	open := strings.Index(text, "<")
	if open == -1 || !strings.HasSuffix(text, ">") {
		return text, nil
	}
	return strings.TrimSpace(text[:open]), lexical.SplitTopLevel(text[open+1 : len(text)-1])
}
