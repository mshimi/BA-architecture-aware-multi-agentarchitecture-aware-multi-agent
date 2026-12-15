package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Parse reads the declarations of one Java source file. It never fails:
// on code it does not understand it simply finds less.
func Parse(path, source string) syntax.File {
	source = strings.TrimPrefix(source, byteOrderMark)
	p := &parser{
		source: blankComments(source),
		tokens: tokenize(blankCommentsAndLiterals(source)),
		file:   syntax.File{Path: path},
	}
	for i := 0; i < len(p.tokens); i++ {
		i = p.step(i)
	}
	p.closeUnfinished()
	addImplicitMembers(&p.file)
	p.file.Names = collectNames(p.tokens)
	return p.file
}

// collectNames returns every name in the code that may refer to a type:
// a dotted name such as "Order", "Order.Line" or "com.shop.Order.create"
// with at least one part starting with a capital letter. Package and import
// lines are skipped, they are read separately.
func collectNames(tokens []token) []syntax.NameUse {
	seen := map[string]bool{}
	var names []syntax.NameUse

	for i := 0; i < len(tokens); i++ {
		text := tokens[i].text

		if text == "package" || text == "import" {
			for i < len(tokens) && tokens[i].text != ";" {
				i++ // skip the whole statement
			}
			continue
		}
		// Start only at the beginning of a name, not after a dot as in foo().Bar.
		if !lexical.IsIdentifier(text) || tokenAt(tokens, i-1) == "." {
			continue
		}

		line := tokens[i].line
		name, end := readQualifiedName(tokens, i)
		i = end - 1

		if hasCapitalizedPart(name) && !seen[name] {
			seen[name] = true
			names = append(names, syntax.NameUse{Name: name, Line: line})
		}
	}
	return names
}

// hasCapitalizedPart is true when a part of a dotted name starts with a
// capital letter. Java types are written that way; variables and packages
// are not.
func hasCapitalizedPart(name string) bool {
	for _, part := range strings.Split(name, ".") {
		if part != "" && part[0] >= 'A' && part[0] <= 'Z' {
			return true
		}
	}
	return false
}
