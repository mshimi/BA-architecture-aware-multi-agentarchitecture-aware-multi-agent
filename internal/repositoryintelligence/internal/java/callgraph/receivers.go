package callgraph

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// stringType is the type of a string literal argument. A String fits only
// a String parameter, so "abc" rules out an overload that takes an Order.
const stringType = "java.lang.String"

// isStringType is true for a parameter written as String.
func isStringType(typeText string) bool {
	name := lexical.BaseTypeName(typeText)
	return name == "String" || name == stringType
}

// argumentType returns the type of an argument when it can be seen: a
// string literal, new X(...), a cast (X) y, this, a variable, parameter or
// field, or the result of a project method (find(id), a.b().c()). It is
// "" when the type is not known.
func (g *CallGraph) argumentType(callerType string, caller syntax.Method, argument string, line int) string {
	argument = strings.TrimPrefix(strings.TrimSpace(argument), "this.")
	switch {
	case argument == "this":
		return callerType
	case strings.HasPrefix(argument, `"`):
		return stringType // "a" and "a" + b are both a String
	case isNewExpression(argument):
		name := strings.TrimSpace(argument[len("new "):])
		if end := strings.IndexAny(name, "(<{["); end != -1 {
			name = name[:end]
		}
		return g.ResolveType(callerType, name)
	case strings.HasPrefix(argument, "("):
		// A cast: (Order) value. A parenthesized expression is not known.
		closing := strings.Index(argument, ")")
		name := strings.TrimSpace(argument[1:max(closing, 1)])
		rest := strings.TrimSpace(argument[closing+1:])
		if closing == -1 || rest == "" || !isTypeName(name) {
			return ""
		}
		return g.ResolveType(callerType, name)
	case strings.HasSuffix(argument, ")"):
		return g.inferType(callerType, caller, argument, line, 0)
	case lexical.IsIdentifier(argument) && lexical.StartsLowercase(argument) && !strings.ContainsAny(argument, ".()[] "):
		return g.receiverType(callerType, caller, syntax.Call{Kind: syntax.CallMethod, Receiver: argument, Line: line})
	case ternaryBranch(argument) != "":
		return g.argumentType(callerType, caller, ternaryBranch(argument), line) // flag ? Key.A : Key.B
	}
	if owner, name, ok := g.constantReference(callerType, argument); ok {
		// Key.IMPRINT: an enum constant or a static field of a class.
		if written, context := g.fieldType(owner, name); written != "" {
			return g.ResolveType(context, written)
		}
		if g.types[owner].typ.Kind == "enum" {
			return owner
		}
	}
	return ""
}

// constantReference splits "Key.IMPRINT" or "Paths.BASE" into the project
// type and the name after it. ok is false for anything else.
func (g *CallGraph) constantReference(callerType, argument string) (string, string, bool) {
	dot := strings.LastIndex(argument, ".")
	if dot <= 0 || strings.ContainsAny(argument, "()[] <>\"'") {
		return "", "", false
	}
	owner := g.ResolveType(callerType, argument[:dot])
	name := argument[dot+1:]
	if owner == "" || !lexical.IsIdentifier(name) {
		return "", "", false
	}
	return owner, name, true
}

// ternaryBranch returns the first branch of "flag ? a : b", or "".
func ternaryBranch(text string) string {
	depth := 0
	question := -1
	inQuotes := false
	for i := 0; i < len(text); i++ {
		switch c := text[i]; {
		case c == '\\' && inQuotes:
			i++
		case c == '"':
			inQuotes = !inQuotes
		case inQuotes:
		case c == '(' || c == '[' || c == '{' || c == '<':
			depth++
		case c == ')' || c == ']' || c == '}' || c == '>':
			depth--
		case c == '?' && depth == 0 && question == -1:
			question = i
		case c == ':' && depth == 0 && question != -1:
			if i+1 < len(text) && text[i+1] == ':' {
				i++ // a method reference
				continue
			}
			return strings.TrimSpace(text[question+1 : i])
		}
	}
	return ""
}

// isTypeName is true for a written type name: Order, Hold.PlaceHold.
func isTypeName(text string) bool {
	if text == "" || lexical.StartsLowercase(text[strings.LastIndex(text, ".")+1:]) {
		return false
	}
	for _, part := range strings.Split(text, ".") {
		if !lexical.IsIdentifier(part) || strings.ContainsAny(part, " +-*/<>()") {
			return false
		}
	}
	return true
}

// receiverType finds the type of a call's receiver, looking where Java
// looks: a parameter, a local variable, a field, then a class name for a
// static call.
func (g *CallGraph) receiverType(typeName string, method syntax.Method, call syntax.Call) string {
	receiver := call.Receiver
	if receiver == "" || receiver == "this" {
		return typeName
	}
	if receiver == syntax.ChainedReceiver {
		switch {
		case call.Chain == "":
			return ""
		case strings.HasSuffix(call.Chain, ")"):
			// entity.getStatus().canTransitionTo(s): the type the chain returns.
			return g.inferType(typeName, method, call.Chain, call.Line, 0)
		default:
			if resolved := g.ResolveType(typeName, call.Chain); resolved != "" {
				return resolved // com.shop.Util.format(x)
			}
			return g.fieldChainType(typeName, method, call.Chain, call.Line) // policy.usage.covers()
		}
	}
	for _, param := range method.Params() {
		if param.Name == receiver {
			return g.ResolveType(typeName, param.Type)
		}
	}
	if local, found := localBefore(method, receiver, call.Line, call.Offset); found {
		switch {
		case local.Type == "var" && local.ForEach:
			// for (var line : order.lines()): an element of the iterable.
			return g.elementTypeOf(typeName, method, local.Initializer, local.Line)
		case local.Type == "var":
			return g.inferType(typeName, method, local.Initializer, local.Line, 0)
		case local.Type == syntax.LambdaType:
			return g.lambdaParameterType(typeName, method, local)
		}
		return g.ResolveType(typeName, local.Type)
	}
	if fieldType, context := g.fieldType(typeName, receiver); fieldType != "" {
		return g.ResolveType(context, fieldType)
	}
	return g.ResolveType(typeName, receiver) // OrderMapper.toEntity(...)
}

// fieldChainType returns the type of a variable or of a chain of field
// accesses: "configuration", "this.configuration" or "policy.usage". The
// first name is a variable, parameter or field; each further name is a
// field of the type before it. It is "" when a step is not known.
func (g *CallGraph) fieldChainType(typeName string, method syntax.Method, chain string, line int) string {
	ownField := strings.HasPrefix(chain, "this.")
	parts := strings.Split(strings.TrimPrefix(chain, "this."), ".")
	if !lexical.IsIdentifier(parts[0]) || !lexical.StartsLowercase(parts[0]) {
		return ""
	}
	var current string
	if ownField {
		// this.configuration: the field, never a local with the same name
		// (var configuration = this.configuration would refer to itself).
		if written, context := g.fieldType(typeName, parts[0]); written != "" {
			current = g.ResolveType(context, written)
		}
	} else {
		current = g.receiverType(typeName, method, syntax.Call{Kind: syntax.CallMethod, Receiver: parts[0], Line: line})
	}
	for _, name := range parts[1:] {
		if current == "" {
			return ""
		}
		written, context := g.fieldType(current, strings.TrimSpace(name))
		if written == "" {
			return ""
		}
		current = g.ResolveType(context, written)
	}
	return current
}

// fieldType returns the written type of a field a type can use by its
// name, and the type it is written in: a field or record component of the
// type, of a superclass (a protected field of a base class), or of a class
// around it. It is "" when there is no such field.
func (g *CallGraph) fieldType(typeName, name string) (string, string) {
	for scope := typeName; scope != ""; scope = g.types[scope].typ.Outer {
		for _, candidate := range g.TypeAndSupertypes(scope) {
			typ := g.types[candidate].typ
			for _, field := range typ.Fields {
				if field.Name == name {
					return field.Type, candidate
				}
			}
			for _, component := range typ.Components {
				if component.Name == name {
					return component.Type, candidate
				}
			}
		}
	}
	return "", ""
}
