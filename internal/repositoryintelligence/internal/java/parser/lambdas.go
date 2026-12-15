package parser

import (
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// recordLambdaParameters records the untyped parameters of a lambda as
// local variables: x in "x -> ...", a and b in "(a, b) -> ...". tokens[i]
// is the "-" of "->". The call the lambda is passed to is kept, because it
// decides the parameter's type: in orders.stream().map(o -> o.total()), o
// is an element of orders.
func (p *parser) recordLambdaParameters(i int) {
	if len(p.openMethods) == 0 {
		return
	}
	open := p.openMethods[len(p.openMethods)-1]
	if p.depth <= open.depth {
		return
	}

	var names []string
	start := i - 1 // the first token of the parameter list
	switch previous := tokenAt(p.tokens, i-1); {
	case lexical.IsIdentifier(previous):
		names = []string{previous}
	case previous == ")":
		openParen := matchingOpen(p.tokens, i-1)
		if openParen == -1 {
			return
		}
		for j := openParen + 1; j < i-1; j++ {
			text := p.tokens[j].text
			if text == "," {
				continue
			}
			if !lexical.IsIdentifier(text) || (tokenAt(p.tokens, j+1) != "," && j+1 != i-1) {
				return // a typed parameter list, (String s) -> ...: the type is written
			}
			names = append(names, text)
		}
		start = openParen
	default:
		return
	}

	// The call whose argument list holds the lambda.
	argumentsOpen := openArgumentList(p.tokens, start)
	if argumentsOpen < 1 || !lexical.IsIdentifier(p.tokens[argumentsOpen-1].text) {
		return
	}
	nameIndex := argumentsOpen - 1
	receiver := ""
	switch tokenAt(p.tokens, nameIndex-1) {
	case ".":
		receiver = p.chainBefore(nameIndex - 1)
	case ">":
		// users.findById(id).<Result<Void>>map(user -> ...)
		if open := matchingAngle(p.tokens, nameIndex-1); open > 0 && tokenAt(p.tokens, open-1) == "." {
			receiver = p.chainBefore(open - 1)
		}
	}

	// The place of the lambda among the arguments: the commas before it.
	argument := 0
	depth := 0
	for j := argumentsOpen + 1; j < start; j++ {
		switch p.tokens[j].text {
		case "(", "{", "[":
			depth++
		case ")", "}", "]":
			depth--
		case ",":
			if depth == 0 {
				argument++
			}
		}
	}

	// The call around it: sorted(Comparator.comparing(o -> ...)).
	// Going back from the name over balanced parentheses reaches its "(".
	outerOf, outerReceiver := "", ""
	if outerOpen := openArgumentList(p.tokens, nameIndex); outerOpen > 0 && lexical.IsIdentifier(p.tokens[outerOpen-1].text) {
		outerOf = p.tokens[outerOpen-1].text
		if tokenAt(p.tokens, outerOpen-2) == "." {
			outerReceiver = p.chainBefore(outerOpen - 2)
		}
	}

	method := &p.file.Types[open.typeIndex].Methods[open.methodIndex]
	for index, name := range names {
		method.Locals = append(method.Locals, syntax.Field{
			OuterOf:        outerOf,
			OuterReceiver:  outerReceiver,
			Name:           name,
			Type:           syntax.LambdaType,
			Line:           p.tokens[i].line,
			Initializer:    receiver,
			LambdaOf:       p.tokens[nameIndex].text,
			LambdaIndex:    index,
			LambdaArgument: argument,
			Offset:         p.tokens[i].offset,
		})
	}
}

// openArgumentList returns the index of the "(" of the argument list that
// holds the token at index from, or -1.
func openArgumentList(tokens []token, from int) int {
	depth := 0
	for j := from - 1; j >= 0; j-- {
		switch tokens[j].text {
		case ")":
			depth++
		case "(":
			if depth == 0 {
				return j
			}
			depth--
		case ";", "{", "}":
			if depth == 0 {
				return -1
			}
		}
	}
	return -1
}
