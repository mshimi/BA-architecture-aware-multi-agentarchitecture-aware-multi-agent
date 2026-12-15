package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// recordField records a field declared directly in a type body. It is
// called at the "=" or ";" right after the field name:
// "private final OrderService orderService;".
func (p *parser) recordField(i int) {
	if len(p.openTypes) == 0 || p.sawEquals {
		return
	}
	owner := p.openTypes[len(p.openTypes)-1]
	if p.depth != owner.depth+1 {
		return // not directly in the type body
	}

	nameIndex := i - 1
	if !lexical.IsIdentifier(tokenAt(p.tokens, nameIndex)) || nameIndex <= p.declarationStart {
		return // a field needs a type before its name
	}

	// Enum constants "A, B;" and "int a, b;" are lists, not one field.
	// Commas inside type arguments, as in Map<String, Order>, are fine.
	angles := 0
	for j := p.declarationStart; j < nameIndex; j++ {
		switch p.tokens[j].text {
		case "<":
			angles++
		case ">":
			angles--
		case "(":
			return
		case ",":
			if angles == 0 {
				return
			}
		}
	}

	from := p.tokens[p.declarationStart].offset
	to := p.tokens[nameIndex].offset
	typ := &p.file.Types[owner.index]
	initializer := ""
	if p.tokens[i].text == "=" {
		initializer = shortExpression(p.source, p.tokens[i].offset+1, ";,") // "a = 1, b = 2"
	}

	typ.Fields = append(typ.Fields, syntax.Field{
		Name:        p.tokens[nameIndex].text,
		Type:        strings.TrimSpace(p.source[from:to]),
		Modifiers:   p.modifiers,
		Line:        p.tokens[nameIndex].line,
		Annotations: p.annotations,
		Initializer: initializer,
	})
}
