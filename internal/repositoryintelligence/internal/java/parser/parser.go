package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// modifierKeywords are the modifiers that can appear before a type, a method
// or a field.
var modifierKeywords = map[string]bool{
	"public":       true,
	"protected":    true,
	"private":      true,
	"static":       true,
	"final":        true,
	"abstract":     true,
	"sealed":       true,
	"non-sealed":   true,
	"strictfp":     true,
	"default":      true, // default methods in interfaces
	"synchronized": true,
	"native":       true,
	"transient":    true,
	"volatile":     true,
}

// parser walks the tokens of one file and collects the declarations.
type parser struct {
	source string
	tokens []token
	file   syntax.File

	depth int // current brace depth

	// What was seen since the last ";", "{" or "}". It belongs to whatever
	// is declared next.
	annotations      []syntax.Annotation
	modifiers        []string
	pendingLine      int  // line of the first pending annotation or modifier; 0 if none
	declarationStart int  // index of the first token after the annotations and modifiers
	sawEquals        bool // an "=" was seen: this is a field initializer, not a declaration

	openTypes   []openType   // types whose closing brace is not reached yet
	openMethods []openMethod // methods whose closing brace is not reached yet
}

// openType is a type whose closing brace has not been reached yet.
type openType struct {
	index int // position in File.Types
	depth int // brace depth just outside the type's body
}

// openMethod is a method whose closing brace has not been reached yet.
type openMethod struct {
	typeIndex   int // position of the owning type in File.Types
	methodIndex int // position in Type.Methods
	depth       int // brace depth just outside the method's body
}

// step handles the token at i. It returns the index of the last token it
// used, so the loop continues after it.
func (p *parser) step(i int) int {
	text := p.tokens[i].text

	switch {
	case text == "@" && tokenAt(p.tokens, i+1) == "interface":
		// "@interface" declares an annotation type; handled at "interface".

	case text == "@":
		return p.readAnnotation(i)

	case text == "package":
		return p.readPackage(i)

	case text == "import":
		return p.readImport(i)

	case text == "non" && tokenAt(p.tokens, i+1) == "-" && tokenAt(p.tokens, i+2) == "sealed":
		p.addModifier("non-sealed", i)
		p.declarationStart = i + 3
		return i + 2

	case modifierKeywords[text]:
		p.addModifier(text, i)
		p.declarationStart = i + 1

	case typeKind(p.tokens, i) != "":
		return p.readType(i)

	case p.isMethodStart(i):
		return p.readMethod(i)

	case p.isCallStart(i):
		p.recordCall(i)

	case text == "=":
		p.recordField(i)
		p.recordLocal(i)
		p.sawEquals = true

	case text == "-" && tokenAt(p.tokens, i+1) == ">":
		p.recordLambdaParameters(i)
		return i + 1 // both characters of ->

	case text == ":" && tokenAt(p.tokens, i+1) == ":":
		p.recordMethodReference(i)
		return i + 1 // both colons of ::

	case text == ":":
		p.recordLocal(i) // for (Item item : items)

	case text == "instanceof" || text == "case":
		p.recordPatternVariable(i + 1)

	case text == "{":
		p.depth++
		p.clearPending(i)

	case text == "}":
		p.depth--
		p.closeAtCurrentDepth(i)
		p.clearPending(i)

	case text == ";":
		p.recordField(i)
		p.recordLocal(i)
		p.clearPending(i)
	}
	return i
}

// clearPending forgets the annotations and modifiers after a ";", "{" or
// "}" at index i.
func (p *parser) clearPending(i int) {
	p.annotations = nil
	p.modifiers = nil
	p.pendingLine = 0
	p.declarationStart = i + 1
	p.sawEquals = false
}

func (p *parser) addModifier(text string, i int) {
	p.modifiers = append(p.modifiers, text)
	if p.pendingLine == 0 {
		p.pendingLine = p.tokens[i].line
	}
}

// startLine is the line of the first pending annotation or modifier, or the
// line of tokens[i] if there is none.
func (p *parser) startLine(i int) int {
	if p.pendingLine != 0 {
		return p.pendingLine
	}
	return p.tokens[i].line
}

// readAnnotation reads "@Name" or "@Name(arguments)" starting at i.
func (p *parser) readAnnotation(i int) int {
	name, end := readQualifiedName(p.tokens, i+1)
	annotation := syntax.Annotation{Name: name}
	if p.pendingLine == 0 {
		p.pendingLine = p.tokens[i].line
	}

	// Keep the raw arguments from the original source, because cleaning
	// removed the string values. Then skip them, they may contain braces:
	// @A(x = {"a"}).
	if tokenAt(p.tokens, end) == "(" {
		closing := indexOfClosing(p.tokens, end, "(", ")")
		annotation.Arguments = p.textBetween(end, closing)
		end = closing + 1
	}

	p.annotations = append(p.annotations, annotation)
	p.declarationStart = end
	return end - 1
}

// readPackage reads "package a.b.c;" starting at i.
func (p *parser) readPackage(i int) int {
	name, end := readQualifiedName(p.tokens, i+1)
	p.file.Package = name
	p.file.PackageAnnotations = p.annotations
	p.clearPending(end - 1)
	return end - 1
}

// readImport reads "import [static] a.b.C;" starting at i.
func (p *parser) readImport(i int) int {
	j := i + 1
	static := tokenAt(p.tokens, j) == "static"
	if static {
		j++
	}
	name, end := readQualifiedName(p.tokens, j)
	p.file.Imports = append(p.file.Imports, syntax.Import{
		Name:     name,
		Static:   static,
		Wildcard: strings.HasSuffix(name, ".*"),
		Line:     p.tokens[i].line,
	})
	return end - 1
}
