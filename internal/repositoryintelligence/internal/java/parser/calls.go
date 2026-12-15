package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// notCallNames are words followed by "(" that are not method calls.
var notCallNames = map[string]bool{
	"if": true, "for": true, "while": true, "switch": true, "catch": true,
	"synchronized": true, "return": true, "throw": true, "assert": true,
	"try": true, "super": true, "this": true, "new": true, "case": true,
}

// isCallStart reports whether tokens[i] is, inside a method body, the name
// of a called method ("name(", "x.name(") or of a created class
// ("new Name(", "new Name<>(").
func (p *parser) isCallStart(i int) bool {
	if len(p.openMethods) == 0 {
		return false
	}
	if p.depth <= p.openMethods[len(p.openMethods)-1].depth {
		return false // not inside the body
	}

	text := p.tokens[i].text
	if !lexical.IsIdentifier(text) || notCallNames[text] {
		return false
	}
	next := tokenAt(p.tokens, i+1)
	if next == "(" {
		return true
	}
	return next == "<" && tokenAt(p.tokens, i-1) == "new"
}

// recordCall adds the call at tokens[i] to the method whose body we are in.
func (p *parser) recordCall(i int) {
	open := p.openMethods[len(p.openMethods)-1]
	method := &p.file.Types[open.typeIndex].Methods[open.methodIndex]

	call := syntax.Call{
		Kind:          syntax.CallMethod,
		Name:          p.tokens[i].text,
		Line:          p.tokens[i].line,
		Offset:        p.tokens[i].offset,
		FirstArgument: p.firstArgument(i + 1),
		Arguments:     p.arguments(i + 1),
	}
	// The dot before the name: x.name(, or x.<T>name( with type arguments.
	dot := -1
	switch tokenAt(p.tokens, i-1) {
	case ".":
		dot = i - 1
	case ">":
		if open := matchingAngle(p.tokens, i-1); open > 0 && tokenAt(p.tokens, open-1) == "." {
			dot = open - 1
		}
	}

	// new Outer.Inner(...): walk back over the dotted name to find "new".
	start := i
	for tokenAt(p.tokens, start-1) == "." && lexical.IsIdentifier(tokenAt(p.tokens, start-2)) {
		start -= 2
	}

	switch {
	case tokenAt(p.tokens, start-1) == "new":
		call.Kind = syntax.CallNew
		if start < i {
			from := p.tokens[start].offset
			to := p.tokens[i].offset + len(p.tokens[i].text)
			call.Name = strings.ReplaceAll(p.source[from:to], " ", "")
		}

	case dot == -1:
		// name(...): a method of the own class

	case tokenAt(p.tokens, dot-2) == "." && tokenAt(p.tokens, dot-3) == "this":
		// this.field.name(...)
		call.Receiver = tokenAt(p.tokens, dot-1)

	case lexical.IsIdentifier(tokenAt(p.tokens, dot-1)) && tokenAt(p.tokens, dot-2) != ".":
		// x.name(...) or List.<T>of(...): x is a field, a parameter, a
		// variable or a class
		call.Receiver = tokenAt(p.tokens, dot-1)

	default:
		// a.b().name(...) or com.x.Y.name(...): the receiver is kept as
		// written; the call graph infers its type.
		call.Receiver = syntax.ChainedReceiver
		call.Chain = p.chainBefore(dot)
	}

	method.Calls = append(method.Calls, call)
}

// recordMethodReference records a method reference as a call: the method
// is handed over to be called, as in .map(HoldInformation::from) or
// .then(holds::save). tokens[i] is the first colon of ::. Order::new is a
// constructor call.
func (p *parser) recordMethodReference(i int) {
	if len(p.openMethods) == 0 {
		return
	}
	open := p.openMethods[len(p.openMethods)-1]
	if p.depth <= open.depth {
		return // not inside a body
	}
	name := tokenAt(p.tokens, i+2)
	receiver := tokenAt(p.tokens, i-1)
	if !lexical.IsIdentifier(name) || (!lexical.IsIdentifier(receiver) && receiver != ")" && receiver != ">") {
		return
	}

	call := syntax.Call{Kind: syntax.CallMethod, Name: name, Line: p.tokens[i].line, Offset: p.tokens[i].offset}
	switch {
	case name == "new":
		// Order::new: the class, maybe with its package.
		call.Kind = syntax.CallNew
		call.Name = strings.ReplaceAll(p.chainBefore(i), " ", "")
		if call.Name == "" {
			return
		}
	case receiver == "this":
		// this::validate: a method of the own class
	case lexical.IsIdentifier(receiver) && tokenAt(p.tokens, i-2) != ".":
		call.Receiver = receiver // holds::save, HoldInformation::from, super::x
	default:
		// a.b()::m or com.shop.Util::format
		call.Receiver = syntax.ChainedReceiver
		call.Chain = p.chainBefore(i)
	}
	// rides.stream().map(this::status): status takes one element of rides.
	if argumentsOpen := openArgumentList(p.tokens, i); argumentsOpen > 1 && syntax.ElementMethods[p.tokens[argumentsOpen-1].text] && tokenAt(p.tokens, argumentsOpen-2) == "." {
		call.ElementsOf = p.chainBefore(argumentsOpen - 2)
	}
	method := &p.file.Types[open.typeIndex].Methods[open.methodIndex]
	method.Calls = append(method.Calls, call)
}

// chainBefore returns the receiver expression that ends right before the
// "." at index dot: "entity.getStatus()" or "new Order(id).lines()" or
// "com.shop.Util". It walks back over names, dots and calls.
func (p *parser) chainBefore(dot int) string {
	start := -1
	for j := dot; j > 0; {
		k := j - 1
		if p.tokens[k].text == ")" {
			open := matchingOpen(p.tokens, k)
			if open < 0 {
				break
			}
			if open == 0 || !lexical.IsIdentifier(p.tokens[open-1].text) || parenKeywords[p.tokens[open-1].text] {
				// ((Line) value).total(): an expression in parentheses
				// starts the chain.
				start = open
				break
			}
			k = open - 1 // the name of the call
		}
		if !lexical.IsIdentifier(p.tokens[k].text) {
			break
		}
		start = k
		if tokenAt(p.tokens, k-1) == "new" {
			start = k - 1
			break
		}
		if tokenAt(p.tokens, k-1) != "." {
			break
		}
		j = k - 1
	}
	if start == -1 {
		return ""
	}
	return strings.TrimSpace(p.source[p.tokens[start].offset:p.tokens[dot].offset])
}

// parenKeywords are words that stand before "(" without being a call:
// return ((Line) value).total().
var parenKeywords = map[string]bool{
	"if": true, "while": true, "for": true, "switch": true, "synchronized": true, "catch": true,
	"return": true, "throw": true, "case": true, "yield": true, "else": true, "assert": true,
}
