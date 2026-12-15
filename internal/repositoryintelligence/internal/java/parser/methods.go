package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// isMethodStart reports whether tokens[i] is the name of a method or
// constructor declared directly in a type body: "ReturnType name(" or,
// for a constructor, "TypeName(".
func (p *parser) isMethodStart(i int) bool {
	if len(p.openTypes) == 0 || p.sawEquals {
		return false
	}
	owner := p.openTypes[len(p.openTypes)-1]
	if p.depth != owner.depth+1 {
		return false // not directly in the type body, e.g. inside a method
	}
	if !lexical.IsIdentifier(p.tokens[i].text) || tokenAt(p.tokens, i+1) != "(" {
		return false
	}
	if tokenAt(p.tokens, i-1) == "." {
		return false // a call in an enum constant: PAID(Duration.ofHours(1))
	}

	hasReturnType := p.declarationStart < i
	if !hasReturnType {
		// Only a constructor has no return type. Enum constants such as
		// PAID("p") look the same, but have another name.
		return p.tokens[i].text == p.file.Types[owner.index].Name
	}

	// "NEW, PAID(" is a list of enum constants, not a method.
	return tokenAt(p.tokens, i-1) != ","
}

// readMethod reads a method or constructor whose name is at i.
func (p *parser) readMethod(i int) int {
	owner := p.openTypes[len(p.openTypes)-1]
	closeParen := indexOfClosing(p.tokens, i+1, "(", ")")

	method := syntax.Method{
		Name:        p.tokens[i].text,
		Kind:        "method",
		Modifiers:   p.modifiers,
		Annotations: p.annotations,
		Parameters:  p.textBetween(i+1, closeParen),
		StartLine:   p.startLine(min(p.declarationStart, i)),
	}
	method.ParsedParams = syntax.ParseParams(method.Parameters)

	start := p.declarationStart
	if tokenAt(p.tokens, start) == "<" {
		// <T> T requireData(T data): the type parameters of the method come
		// before the return type.
		if closing := closingAngle(p.tokens, start); closing != -1 && closing < i {
			method.TypeParameters = typeParameters(p.tokens, start)
			start = closing + 1
		}
	}
	if start < i {
		from := p.tokens[start].offset
		to := p.tokens[i].offset
		method.ReturnType = strings.TrimSpace(p.source[from:to])
	} else {
		method.Kind = "constructor"
	}

	typ := &p.file.Types[owner.index]
	typ.Methods = append(typ.Methods, method)
	methodIndex := len(typ.Methods) - 1

	end := endOfMethodHeader(p.tokens, closeParen+1)
	p.clearPending(end - 1)

	if tokenAt(p.tokens, end) == "{" {
		p.openMethods = append(p.openMethods, openMethod{
			typeIndex:   owner.index,
			methodIndex: methodIndex,
			depth:       p.depth,
		})
	} else if end < len(p.tokens) {
		typ.Methods[methodIndex].EndLine = p.tokens[end].line // abstract: ends at ";"
	}

	// Continue at the "{" or ";", so the body is walked normally and local
	// classes inside it are still found.
	return end - 1
}

// closeAtCurrentDepth ends the method or type whose body the "}" at index i
// has just closed.
func (p *parser) closeAtCurrentDepth(i int) {
	line := p.tokens[i].line

	if n := len(p.openMethods); n > 0 && p.openMethods[n-1].depth == p.depth {
		m := p.openMethods[n-1]
		p.file.Types[m.typeIndex].Methods[m.methodIndex].EndLine = line
		p.openMethods = p.openMethods[:n-1]
		return
	}

	if n := len(p.openTypes); n > 0 && p.openTypes[n-1].depth == p.depth {
		p.file.Types[p.openTypes[n-1].index].EndLine = line
		p.openTypes = p.openTypes[:n-1]
	}
}

// closeUnfinished ends types and methods of broken source at the last line.
func (p *parser) closeUnfinished() {
	if len(p.tokens) == 0 {
		return
	}
	lastLine := p.tokens[len(p.tokens)-1].line
	for _, m := range p.openMethods {
		p.file.Types[m.typeIndex].Methods[m.methodIndex].EndLine = lastLine
	}
	for _, t := range p.openTypes {
		p.file.Types[t.index].EndLine = lastLine
	}
}

// textBetween returns the original source between the "(" at open and the
// ")" at close, or "" if close is not a ")".
func (p *parser) textBetween(open, close int) string {
	if tokenAt(p.tokens, close) != ")" {
		return ""
	}
	from := p.tokens[open].offset + 1
	to := p.tokens[close].offset
	return strings.TrimSpace(p.source[from:to])
}

// endOfMethodHeader returns the index of the "{" that opens a method body,
// or of the ";" that ends a method without body. The default value of an
// annotation element may contain braces: String[] names() default {"a"};
func endOfMethodHeader(tokens []token, j int) int {
	isAnnotationElement := tokenAt(tokens, j) == "default"
	braces := 0
	for ; j < len(tokens); j++ {
		switch tokens[j].text {
		case "{":
			if !isAnnotationElement {
				return j
			}
			braces++
		case "}":
			braces--
		case ";":
			if braces == 0 {
				return j
			}
		}
	}
	return len(tokens)
}
