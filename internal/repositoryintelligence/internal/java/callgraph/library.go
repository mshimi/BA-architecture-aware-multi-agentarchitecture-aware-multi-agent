package callgraph

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// javaLang are the types of java.lang, which need no import.
var javaLang = map[string]bool{
	"String": true, "Object": true, "Integer": true, "Long": true, "Boolean": true, "Double": true,
	"Character": true, "Math": true, "StringBuilder": true, "Thread": true, "Runnable": true,
	"Iterable": true, "Comparable": true, "Class": true, "Enum": true, "Record": true, "System": true,
	"Exception": true, "RuntimeException": true, "Number": true, "CharSequence": true,
}

// objectMethods are declared by java.lang.Object, not by the receiver's type.
var objectMethods = map[string]bool{
	"getClass": true, "hashCode": true, "equals": true, "toString": true, "clone": true,
	"notify": true, "notifyAll": true, "wait": true, "finalize": true,
}

// libraryTypeName returns the full name of a library type written in a
// type: through the imports of its file, as written when it is already
// qualified, or java.lang. It is "" when the package cannot be told, e.g.
// behind a wildcard import.
func (g *CallGraph) libraryTypeName(typeName, written string) string {
	if lexical.StartsLowercase(written) && strings.Contains(written, ".") {
		return written // written with its package
	}
	first, rest, _ := strings.Cut(written, ".")
	for _, imported := range g.types[typeName].file.Imports {
		if !imported.Static && !imported.Wildcard && lexical.LastPart(imported.Name) == first {
			if rest != "" {
				return imported.Name + "." + rest
			}
			return imported.Name
		}
	}
	if javaLang[first] {
		return "java.lang." + written
	}
	return ""
}

// withoutTypeArguments removes every <...> from a type:
// "Configurer<HttpSecurity>.Registry" gives "Configurer.Registry".
func withoutTypeArguments(text string) string {
	var result strings.Builder
	depth := 0
	for i := 0; i < len(text); i++ {
		switch text[i] {
		case '<':
			depth++
		case '>':
			depth--
		default:
			if depth == 0 {
				result.WriteByte(text[i])
			}
		}
	}
	return strings.TrimSpace(result.String())
}
