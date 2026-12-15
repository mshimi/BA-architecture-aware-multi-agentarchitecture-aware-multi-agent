package callgraph

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// localBefore returns the local variable with the given name that is
// declared closest before the line. Scopes are not tracked, so the nearest
// declaration above the call is the best guess.
func localBefore(method syntax.Method, name string, line, offset int) (syntax.Field, bool) {
	var best syntax.Field
	found := false
	for _, local := range method.Locals {
		if local.Name != name || local.Line > line {
			continue
		}
		if local.Line == line && offset != 0 && local.Offset > offset {
			continue // declared after the use on the same line
		}
		if !found || local.Line > best.Line || (local.Line == best.Line && local.Offset >= best.Offset) {
			best = local
			found = true
		}
	}
	return best, found
}

// firstArgument returns the first argument of an argument list:
// "a.b(c, d), \"x, y\"" gives "a.b(c, d)".
func firstArgument(arguments string) string {
	depth := 0
	inQuotes := false
	for i := 0; i < len(arguments); i++ {
		switch c := arguments[i]; {
		case c == '\\' && inQuotes:
			i++
		case c == '"':
			inQuotes = !inQuotes
		case inQuotes:
		case c == '(' || c == '[' || c == '{':
			depth++
		case c == ')' || c == ']' || c == '}':
			depth--
		case c == ',' && depth == 0:
			return strings.TrimSpace(arguments[:i])
		}
	}
	return strings.TrimSpace(arguments)
}

// closingParen returns the index of the ")" that closes the "(" at open,
// or -1.
func closingParen(text string, open int) int {
	depth := 0
	for i := open; i < len(text); i++ {
		switch text[i] {
		case '(':
			depth++
		case ')':
			depth--
			if depth == 0 {
				return i
			}
		}
	}
	return -1
}

// has is true when the list holds the word.
func has(list []string, word string) bool {
	for _, item := range list {
		if item == word {
			return true
		}
	}
	return false
}

// isNewExpression is true for "new Order(...)" alone, not for a chain that
// starts with it: "new Builder().build()" is the result of build().
func isNewExpression(text string) bool {
	if !strings.HasPrefix(text, "new ") {
		return false
	}
	open := strings.IndexAny(text, "({")
	if open == -1 {
		return true
	}
	if text[open] == '{' {
		return strings.HasSuffix(text, "}") // new String[]{...}
	}
	return closingParen(text, open) == len(text)-1
}

// sameNameOnLine is true when two local variables of a method share a name
// on one line, as in map(x -> x.a()).map(x -> x.b()). The same text then
// means different things, so it is not remembered.
func sameNameOnLine(method syntax.Method, line int) bool {
	seen := map[string]bool{}
	for _, local := range method.Locals {
		if local.Line != line {
			continue
		}
		if seen[local.Name] {
			return true
		}
		seen[local.Name] = true
	}
	return false
}
