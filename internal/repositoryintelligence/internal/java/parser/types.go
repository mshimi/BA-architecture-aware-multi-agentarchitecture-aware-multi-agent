package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/naming"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// readType reads a type declaration whose keyword is at i.
func (p *parser) readType(i int) int {
	body := indexOfBody(p.tokens, i+2)
	if body == -1 {
		return i // not a real declaration
	}

	name := p.tokens[i+1].text
	outer := ""
	if len(p.openTypes) > 0 {
		outer = p.file.Types[p.openTypes[len(p.openTypes)-1].index].QualifiedName
	}

	extends, implements, arguments := readSupertypes(p.source, p.tokens, i+2, body)

	kind := typeKind(p.tokens, i)
	var components []syntax.Field
	if kind == "record" {
		components = recordComponents(p.recordHeader(i+2, body))
	}

	p.file.Types = append(p.file.Types, syntax.Type{
		Name:               name,
		QualifiedName:      naming.Qualify(p.file.Package, outer, name),
		Components:         components,
		TypeParameters:     typeParameters(p.tokens, i+2),
		Kind:               kind,
		Modifiers:          p.modifiers,
		Annotations:        p.annotations,
		Outer:              outer,
		Extends:            extends,
		Implements:         implements,
		SupertypeArguments: arguments,
		StartLine:          p.startLine(i),
	})
	p.openTypes = append(p.openTypes, openType{index: len(p.file.Types) - 1, depth: p.depth})
	p.clearPending(body - 1)

	// Continue at the opening brace; the header (extends, implements,
	// record components) is skipped.
	return body - 1
}

// typeParameters reads the names of the type parameters that start at
// tokens[at]: "<S, F extends Problem>" gives [S F]. It is nil when there
// are none.
func typeParameters(tokens []token, at int) []string {
	if tokenAt(tokens, at) != "<" {
		return nil
	}
	var names []string
	depth := 0
	expectName := true
	for j := at; j < len(tokens); j++ {
		switch text := tokens[j].text; {
		case text == "<":
			depth++
		case text == ">":
			depth--
			if depth == 0 {
				return names
			}
		case text == "," && depth == 1:
			expectName = true
		case expectName && depth == 1 && lexical.IsIdentifier(text):
			names = append(names, text)
			expectName = false
		}
	}
	return names
}

// recordHeader returns the text between the parentheses of a record
// header, from tokens[from] up to the body at tokens[to]:
// "record Order<T>(String id, T item) implements X {" gives "String id, T item".
func (p *parser) recordHeader(from, to int) string {
	for j := from; j < to; j++ {
		if p.tokens[j].text != "(" {
			continue
		}
		depth := 0
		for k := j; k < to; k++ {
			switch p.tokens[k].text {
			case "(":
				depth++
			case ")":
				depth--
				if depth == 0 {
					return p.source[p.tokens[j].offset+1 : p.tokens[k].offset]
				}
			}
		}
		return ""
	}
	return ""
}

// readSupertypes reads the names after "extends" and "implements" in a type
// header, from tokens[from] up to the opening brace at tokens[to]:
//
//	class Order<T extends Item> extends BaseEntity implements Serializable, Comparable<Order>
//	-> extends [BaseEntity], implements [Serializable Comparable]
//
// Type arguments in <...> and record components in (...) are skipped; the
// type arguments of a supertype are returned apart, by its name.
func readSupertypes(source string, tokens []token, from, to int) (extends, implements []string, arguments map[string][]string) {
	list := "" // "extends", "implements", or "" while in neither list
	angles := 0
	parens := 0

	for j := from; j < to; j++ {
		text := tokens[j].text
		switch {
		case text == "<":
			angles++
		case text == ">":
			angles--
		case text == "(":
			parens++
		case text == ")":
			parens--
		case angles > 0 || parens > 0:
			// inside type arguments or record components
		case text == "extends" || text == "implements":
			list = text
		case text == "permits":
			list = ""
		case lexical.IsIdentifier(text) && list != "" && tokenAt(tokens, j-1) != "@":
			name, end := readQualifiedName(tokens, j)
			if list == "extends" {
				extends = append(extends, name)
			} else {
				implements = append(implements, name)
			}
			if args := typeArgumentsAt(source, tokens, end, to); len(args) > 0 {
				if arguments == nil {
					arguments = map[string][]string{}
				}
				arguments[name] = args
			}
			j = end - 1
		}
	}
	return extends, implements, arguments
}

// typeArgumentsAt reads "<Hold, Hold.HoldId>" when tokens[i] is "<": the
// arguments as written, split at the commas outside nested <...>.
func typeArgumentsAt(source string, tokens []token, i, limit int) []string {
	if i >= limit || tokens[i].text != "<" {
		return nil
	}
	depth := 0
	for j := i; j < limit; j++ {
		switch tokens[j].text {
		case "<":
			depth++
		case ">":
			depth--
			if depth == 0 {
				return lexical.SplitTopLevel(source[tokens[i].offset+1 : tokens[j].offset])
			}
		}
	}
	return nil
}

// typeKind returns the kind of type declared at tokens[i], or "" if
// tokens[i] does not start a type declaration.
func typeKind(tokens []token, i int) string {
	text := tokens[i].text
	previous := tokenAt(tokens, i-1)
	next := tokenAt(tokens, i+1)

	if !lexical.IsIdentifier(next) {
		return ""
	}

	switch text {
	case "class":
		if previous == "." { // Foo.class
			return ""
		}
		return "class"
	case "interface":
		if previous == "@" {
			return "annotation"
		}
		return "interface"
	case "enum":
		return "enum"
	case "record":
		// "record" is only a keyword when followed by a name and "(" or "<".
		afterName := tokenAt(tokens, i+2)
		if afterName == "(" || afterName == "<" {
			return "record"
		}
	}
	return ""
}

// indexOfBody returns the index of the "{" that opens a type body, starting
// the search at i. It ignores braces inside parentheses (record components
// with annotation arguments). Returns -1 if a ";" comes first.
func indexOfBody(tokens []token, i int) int {
	parens := 0
	for ; i < len(tokens); i++ {
		switch tokens[i].text {
		case "(":
			parens++
		case ")":
			parens--
		case "{":
			if parens == 0 {
				return i
			}
		case ";":
			if parens == 0 {
				return -1
			}
		}
	}
	return -1
}

// readQualifiedName reads a name like "com.shop.Order" or "com.shop.*"
// starting at tokens[i]. It returns the name and the index after it.
func readQualifiedName(tokens []token, i int) (string, int) {
	var parts []string
	for i < len(tokens) && lexical.IsIdentifier(tokens[i].text) {
		parts = append(parts, tokens[i].text)
		i++

		if tokenAt(tokens, i) != "." {
			break
		}
		next := tokenAt(tokens, i+1)
		if next == "*" {
			parts = append(parts, "*")
			i += 2
			break
		}
		if !lexical.IsIdentifier(next) {
			break
		}
		i++ // skip the dot
	}
	return strings.Join(parts, "."), i
}
