package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// notTypeNames are words that can stand right before a name followed by
// "=", ":" or ";" without being a type: "return total;", "case PAID:".
var notTypeNames = map[string]bool{
	"return": true, "throw": true, "new": true, "case": true, "yield": true,
	"else": true, "break": true, "continue": true, "assert": true,
	"default": true, "goto": true, "do": true, "instanceof": true,
}

// recordLocal records a local variable declared in a method body. It is
// called at the "=", ":" or ";" after a possible variable name and checks
// that a type is written right before that name:
//
//	Cart cart = ...;   List<Item> items;   for (Item item : items)
//	var order = new Order(...);   (the type is read from the right side)
func (p *parser) recordLocal(i int) {
	if len(p.openMethods) == 0 {
		return
	}
	open := p.openMethods[len(p.openMethods)-1]
	if p.depth <= open.depth {
		return // not inside the body
	}

	nameIndex := i - 1
	name := tokenAt(p.tokens, nameIndex)
	if !lexical.IsIdentifier(name) || notTypeNames[name] {
		return
	}
	typeStart := p.typeStartBefore(nameIndex)
	if typeStart == -1 || notTypeNames[p.tokens[typeStart].text] {
		return
	}

	typeText := strings.TrimSpace(p.source[p.tokens[typeStart].offset:p.tokens[nameIndex].offset])
	initializer := ""
	forEach := p.tokens[i].text == ":"
	switch {
	case forEach:
		// for (Item item : items): the variable is an element of items.
		initializer = shortExpression(p.source, p.tokens[i].offset+1, ")")
	case p.tokens[i].text == "=":
		// String url = BASE + "/x": test URLs are built this way.
		initializer = shortExpression(p.source, p.tokens[i].offset+1, ";")
	}
	if typeText == "var" && !forEach {
		if p.tokens[i].text != "=" {
			return
		}
		if tokenAt(p.tokens, i+1) == "new" {
			// var order = new Order(...): the type is the created class,
			// with its type arguments: var lines = new ArrayList<Line>().
			var next int
			typeText, next = readQualifiedName(p.tokens, i+2)
			if typeText == "" {
				return
			}
			if tokenAt(p.tokens, next) == "<" && tokenAt(p.tokens, next+1) != ">" {
				if closing := closingAngle(p.tokens, next); closing != -1 {
					typeText = strings.TrimSpace(p.source[p.tokens[i+2].offset : p.tokens[closing].offset+1])
				}
			}
		} else if initializer == "" {
			// var hold = holds.findById(id).orElseThrow(): the call graph
			// infers the type from the initializer, so without one the
			// variable says nothing.
			return
		}
	}

	method := &p.file.Types[open.typeIndex].Methods[open.methodIndex]
	method.Locals = append(method.Locals, syntax.Field{Name: name, Type: typeText, Line: p.tokens[nameIndex].line, Initializer: initializer, ForEach: forEach, Offset: p.tokens[nameIndex].offset})
}

// recordPatternVariable records the variable of a type pattern, whose type
// starts at tokens[start]: "x instanceof Order order" and
// "case Order order ->". A pattern without a variable (case RED ->) or a
// record pattern (case Point(var x, var y)) records nothing.
func (p *parser) recordPatternVariable(start int) {
	if len(p.openMethods) == 0 {
		return
	}
	open := p.openMethods[len(p.openMethods)-1]
	if p.depth <= open.depth {
		return // not inside the body
	}
	j := start
	if tokenAt(p.tokens, j) == "final" {
		j++
	}
	typeStart := j
	if !lexical.IsIdentifier(tokenAt(p.tokens, j)) {
		return
	}
	for tokenAt(p.tokens, j+1) == "." && lexical.IsIdentifier(tokenAt(p.tokens, j+2)) {
		j += 2
	}
	j++
	if tokenAt(p.tokens, j) == "<" {
		depth := 0
		for ; j < len(p.tokens); j++ {
			if p.tokens[j].text == "<" {
				depth++
			}
			if p.tokens[j].text == ">" {
				depth--
				if depth == 0 {
					break
				}
			}
		}
		j++
	}
	for tokenAt(p.tokens, j) == "[" && tokenAt(p.tokens, j+1) == "]" {
		j += 2
	}
	name := tokenAt(p.tokens, j)
	if !lexical.IsIdentifier(name) || notTypeNames[name] || name == "when" {
		return
	}
	typeText := strings.TrimSpace(p.source[p.tokens[typeStart].offset:p.tokens[j].offset])
	method := &p.file.Types[open.typeIndex].Methods[open.methodIndex]
	method.Locals = append(method.Locals, syntax.Field{Name: name, Type: typeText, Line: p.tokens[j].line, Offset: p.tokens[j].offset})
}

// typeStartBefore returns the index of the first token of a type that ends
// right before tokens[nameIndex], or -1 if there is no type there. It walks
// back over [] , <...> and dotted names: "Map<String, Item>", "Order[]",
// "CartEvent.ItemAdded".
func (p *parser) typeStartBefore(nameIndex int) int {
	j := nameIndex - 1

	for tokenAt(p.tokens, j) == "]" && tokenAt(p.tokens, j-1) == "[" {
		j -= 2
	}
	if tokenAt(p.tokens, j) == ">" {
		if tokenAt(p.tokens, j-1) == "-" {
			return -1 // the arrow of a lambda or switch case: "-> total;"
		}
		depth := 0
		for ; j >= 0; j-- {
			if p.tokens[j].text == ">" {
				depth++
			}
			if p.tokens[j].text == "<" {
				depth--
				if depth == 0 {
					break
				}
			}
		}
		j-- // the type name before "<"
	}

	if !lexical.IsIdentifier(tokenAt(p.tokens, j)) {
		return -1
	}
	for tokenAt(p.tokens, j-1) == "." && lexical.IsIdentifier(tokenAt(p.tokens, j-2)) {
		j -= 2
	}

	// The type must start a statement or a declaration, not continue an
	// expression: "a = b" has no type, "x.y = z" neither.
	switch tokenAt(p.tokens, j-1) {
	case ";", "{", "}", "(", ",", ")", "final":
		return j
	}
	return -1
}
