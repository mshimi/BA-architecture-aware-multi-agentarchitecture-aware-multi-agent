package callgraph

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// supertypePath returns the types from typeName up to supertype, both
// included, or nil when supertype is not above typeName.
func (g *CallGraph) supertypePath(typeName, supertype string, seen map[string]bool) []string {
	if typeName == supertype {
		return []string{typeName}
	}
	if seen[typeName] {
		return nil
	}
	seen[typeName] = true
	typ := g.types[typeName].typ
	var written []string
	written = append(written, typ.Extends...)
	written = append(written, typ.Implements...)
	for _, name := range written {
		parent := g.resolveTypeName(typeName, name, false)
		if parent == "" {
			continue
		}
		if path := g.supertypePath(parent, supertype, seen); path != nil {
			return append([]string{typeName}, path...)
		}
	}
	return nil
}

// supertypeArguments returns the type arguments child writes on its
// supertype parent: [TripBuilder] for "extends BookingBuilder<TripBuilder>".
func (g *CallGraph) supertypeArguments(child, parent string) []string {
	typ := g.types[child].typ
	var written []string
	written = append(written, typ.Extends...)
	written = append(written, typ.Implements...)
	for _, name := range written {
		if g.resolveTypeName(child, name, false) == parent {
			return typ.SupertypeArguments[name]
		}
	}
	return nil
}

// containsName is true when one of the names is a whole word of the text.
func containsName(text string, names []string) bool {
	for _, word := range typeWords(text) {
		for _, name := range names {
			if word == name {
				return true
			}
		}
	}
	return false
}

// replaceNames replaces the whole words names[i] in a type text by
// values[i]: ("Optional<T>", [T], [Order]) gives "Optional<Order>".
func replaceNames(text string, names, values []string) string {
	var result strings.Builder
	word := strings.Builder{}
	flush := func() {
		replaced := word.String()
		for i, name := range names {
			if replaced == name && i < len(values) {
				replaced = values[i]
				break
			}
		}
		result.WriteString(replaced)
		word.Reset()
	}
	for i := 0; i < len(text); i++ {
		if lexical.IsIdentPart(text[i]) {
			word.WriteByte(text[i])
			continue
		}
		flush()
		result.WriteByte(text[i])
	}
	flush()
	return result.String()
}

// typeWords returns the names in a type text: "Map<K, List<V>>" gives
// [Map K List V].
func typeWords(text string) []string {
	return strings.FieldsFunc(text, func(r rune) bool {
		return r > 127 || !lexical.IsIdentPart(byte(r))
	})
}

// TypeAndSupertypes returns the type followed by its project superclasses
// and interfaces, nearest first.
func (g *CallGraph) TypeAndSupertypes(typeName string) []string {
	result := []string{typeName}
	seen := map[string]bool{typeName: true}

	for i := 0; i < len(result); i++ {
		entry := g.types[result[i]]
		var supertypes []string
		supertypes = append(supertypes, entry.typ.Extends...)
		supertypes = append(supertypes, entry.typ.Implements...)
		for _, supertype := range supertypes {
			resolved := g.ResolveType(result[i], supertype)
			if resolved != "" && !seen[resolved] {
				seen[resolved] = true
				result = append(result, resolved)
			}
		}
	}
	return result
}
