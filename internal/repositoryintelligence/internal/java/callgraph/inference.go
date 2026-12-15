package callgraph

import (
	"fmt"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// unwrapMethods take the value out of a wrapper: findById(id).orElseThrow(),
// response.getBody(), future.join().
var unwrapMethods = map[string]bool{
	"orElseThrow": true, "get": true, "orElse": true, "orElseGet": true,
	"getBody": true, "join": true, "block": true,
	"getFirst": true, "getLast": true, // one element of a list: lines.getFirst()
}

// streamPicks pick one element of a stream as an Optional:
// lines.stream().findFirst().orElseThrow() is a line.
var streamPicks = map[string]bool{
	"findFirst": true, "findAny": true, "max": true, "min": true,
}

// wrappers hold one value of their first type argument.
var wrappers = map[string]bool{
	"Optional": true, "ResponseEntity": true, "HttpEntity": true,
	"CompletableFuture": true, "Future": true, "CompletionStage": true, "Mono": true,
}

// repositoryMethods are methods a project interface inherits from a Spring
// Data repository (CrudRepository<E, ID>, JpaRepository<E, ID>, ...),
// with their return type written in the entity type E.
var repositoryMethods = map[string]string{
	"findById":         "Optional<E>",
	"findAll":          "List<E>",
	"findAllById":      "List<E>",
	"saveAll":          "List<E>",
	"getById":          "E",
	"getReferenceById": "E",
	"getOne":           "E",
	"save":             "E",
	"saveAndFlush":     "E",
}

// maxChainLength is how many calls of a chain are followed: a Lombok
// builder sets one field per call, Order.builder().a(..).b(..)...build().
const maxChainLength = 40

// inferType infers the type of "var x = <initializer>" from what the source
// shows: the declared return type of the project method that is called
// (also along a chain: a.b().c()), an Optional taken apart with
// orElseThrow()/get()/orElse(), and the entity type of an inherited Spring
// Data method. Anything else stays unknown ("").
func (g *CallGraph) inferType(typeName string, method syntax.Method, initializer string, line, depth int) string {
	if sameNameOnLine(method, line) {
		return g.inferTypeOnce(typeName, method, initializer, line, depth)
	}
	key := fmt.Sprintf("%s@%d|%d|%s", typeName, method.StartLine, line, initializer)
	g.memoMutex.Lock()
	known, done := g.inferred[key]
	if !done {
		g.inferred[key] = "" // while it is worked out: unknown, and no loop
	}
	g.memoMutex.Unlock()
	if done {
		return known
	}
	found := g.inferTypeOnce(typeName, method, initializer, line, depth)
	g.memoMutex.Lock()
	g.inferred[key] = found
	g.memoMutex.Unlock()
	return found
}

// inferTypeOnce is inferType without the memo.
func (g *CallGraph) inferTypeOnce(typeName string, method syntax.Method, initializer string, line, depth int) string {
	text := strings.TrimSpace(initializer)
	if depth > maxChainLength || text == "" {
		return ""
	}
	if !strings.HasSuffix(text, ")") {
		if strings.HasPrefix(text, "(") {
			return g.argumentType(typeName, method, text, line) // var group = (Group) policy
		}
		// var c = configuration, or var usage = policy.usage: a variable
		// or a field, not a call.
		return g.fieldChainType(typeName, method, text, line)
	}
	if isNewExpression(text) {
		name := strings.TrimSpace(text[len("new "):])
		if end := strings.IndexAny(name, "(<"); end != -1 {
			name = name[:end]
		}
		return g.ResolveType(typeName, name)
	}

	if strings.HasPrefix(text, "(") && closingParen(text, 0) == len(text)-1 {
		// ((Individual) o.ticketing()).categories(): the receiver is a
		// cast in parentheses, and the cast says the type.
		return g.argumentType(typeName, method, text[1:len(text)-1], line)
	}
	callText := text // the call whose method is name, for its arguments
	receiverText, name := lexical.SplitLastCall(text)
	if (receiverText == "Objects" || receiverText == "java.util.Objects") && strings.HasPrefix(name, "requireNonNull") {
		// Objects.requireNonNull(pack, "...") hands back pack.
		open := strings.Index(text, "(")
		return g.argumentType(typeName, method, firstArgument(text[open+1:len(text)-1]), line)
	}
	unwrap := false
	if unwrapMethods[name] && receiverText != "" {
		if !strings.HasSuffix(receiverText, ")") {
			// coupon.get() with Optional<Coupon> coupon: the written type
			// says what is inside.
			// lines.get(0) with List<Line> lines: an element.
			written, context := g.genericTypeOf(typeName, method, receiverText, line, depth+1)
			base, arguments := splitTypeArguments(written)
			simple := base[strings.LastIndex(base, ".")+1:]
			if wrappers[simple] && len(arguments) == 1 {
				return g.ResolveType(context, arguments[0])
			}
			if element := libraryReturnType(written, name); element != "" {
				return g.ResolveType(context, element) // byId.get(id) with Map<UUID, Faq> byId
			}
			return ""
		}
		unwrap = true
		callText = receiverText
		receiverText, name = lexical.SplitLastCall(receiverText)
		if streamPicks[name] {
			// lines.stream().filter(...).findFirst().orElseThrow(): an
			// element of lines, or of what a map step made of them.
			elements := syntax.WithoutElementSteps(receiverText)
			if mapped := g.mappedElementType(typeName, method, elements, line); mapped != "" {
				return mapped
			}
			return g.elementTypeOf(typeName, method, elements, line)
		}
	}
	if name == "" {
		return ""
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
	if receiver == "" {
		// A library receiver: maps, lists, streams and Optional are known.
		if written, context := g.genericTypeOf(typeName, method, callText, line, depth+1); written != "" && !unwrap {
			return g.ResolveType(context, written)
		}
		return ""
	}

	returnType, declaringType := g.returnTypeOfCall(receiver, name, callText, typeName, method, line)
	if returnType == "" {
		return ""
	}
	if !unwrap {
		if resolved := g.ResolveType(declaringType, returnType); resolved == "" {
			if bound := g.methodTypeArgument(declaringType, name, returnType, text, typeName, method, line); bound != "" {
				return bound
			}
		}
	}
	if unwrap {
		base, arguments := splitTypeArguments(returnType)
		simple := base[strings.LastIndex(base, ".")+1:]
		if (wrappers[simple] || syntax.Containers[simple]) && len(arguments) >= 1 {
			returnType = arguments[0] // Optional<Hold> -> Hold
		}
	}
	return g.ResolveType(declaringType, returnType)
}

// returnTypeOf returns the return type of a method as written, and the
// type that declares it. A method inherited from a Spring Data repository
// gets its type from the entity type argument.
func (g *CallGraph) returnTypeOf(receiver, name string) (string, string) {
	for _, candidate := range g.TypeAndSupertypes(receiver) {
		if methods := g.MethodsNamed(candidate, name); len(methods) > 0 {
			return g.withTypeArguments(receiver, candidate, methods[0].ReturnType)
		}
	}
	template, known := repositoryMethods[name]
	if !known {
		return "", ""
	}
	for _, candidate := range g.TypeAndSupertypes(receiver) {
		typ := g.types[candidate].typ
		for _, supertype := range typ.Extends {
			if arguments := typ.SupertypeArguments[supertype]; len(arguments) > 0 && g.ResolveType(candidate, supertype) == "" {
				return strings.ReplaceAll(template, "E", arguments[0]), candidate
			}
		}
	}
	return "", ""
}

// withTypeArguments fills the type parameters of a supertype into a type
// written in it, with the type arguments the receiver's class hierarchy
// gives them. In
//
//	abstract class BookingBuilder<T extends BookingBuilder<T>> { T total(Money m) }
//	class TripBuilder extends BookingBuilder<TripBuilder> { }
//
// total() on a TripBuilder returns a TripBuilder. It returns the type and
// the type it must be resolved in.
func (g *CallGraph) withTypeArguments(receiver, declaring, written string) (string, string) {
	path := g.supertypePath(receiver, declaring, map[string]bool{})
	text, context := written, declaring
	for i := len(path) - 1; i >= 1; i-- {
		parent, child := path[i], path[i-1]
		parameters := g.types[parent].typ.TypeParameters
		arguments := g.supertypeArguments(child, parent)
		if len(parameters) == 0 || len(arguments) != len(parameters) || !containsName(text, parameters) {
			break
		}
		text = replaceNames(text, parameters, arguments)
		context = child
	}
	return text, context
}

// methodTypeArgument returns the type a generic method returns when its
// return type is a type variable the arguments decide:
// requireData(T data) called with a BookData gives BookData, and
// read(String json, Class<T> type) called with Title.class gives Title.
func (g *CallGraph) methodTypeArgument(declaring, name, returnType, call, callerType string, caller syntax.Method, line int) string {
	arguments := lexical.SplitParameters(lexical.LastCallArguments(call))
	for _, method := range g.MethodsNamed(declaring, name) {
		if !has(method.TypeParameters, returnType) {
			continue // not a type variable of this method
		}
		for i, param := range method.Params() {
			if i >= len(arguments) {
				break
			}
			argument := strings.TrimSpace(arguments[i])
			switch strings.ReplaceAll(param.Type, " ", "") {
			case returnType:
				if found := g.argumentType(callerType, caller, argument, line); found != "" && found != stringType {
					return found
				}
			case "Class<" + returnType + ">":
				if strings.HasSuffix(argument, ".class") {
					return g.ResolveType(callerType, strings.TrimSuffix(argument, ".class"))
				}
			}
		}
	}
	return ""
}
