package properties

import (
	"strings"
)

// maxPlaceholderDepth stops placeholders that refer to each other.
const maxPlaceholderDepth = 8

// Resolve replaces the placeholders in a text the way Spring does at start:
// "${key}" by the value of key, "${key:default}" by the default when key is
// not set (environment variables are not known, so their default counts).
// Defaults may hold placeholders again: "${a:${b:}}". A placeholder without
// value and default becomes "{}", a value the analysis cannot know.
func (p Properties) Resolve(text string) string {
	return p.resolve(text, 0)
}

func (p Properties) resolve(text string, depth int) string {
	if depth > maxPlaceholderDepth {
		return "{}"
	}
	var result strings.Builder
	for {
		start := strings.Index(text, "${")
		if start == -1 {
			result.WriteString(text)
			return result.String()
		}
		end := closingBrace(text, start+2)
		if end == -1 {
			result.WriteString(text)
			return result.String()
		}
		result.WriteString(text[:start])

		inside := text[start+2 : end]
		key, fallback, hasDefault := cutOutsidePlaceholders(inside)
		switch value, found := p.Lookup(key); {
		case found:
			result.WriteString(p.resolve(value, depth+1))
		case hasDefault:
			result.WriteString(p.resolve(fallback, depth+1))
		default:
			result.WriteString("{}")
		}
		text = text[end+1:]
	}
}

// closingBrace returns the index of the "}" that closes a placeholder whose
// content starts at from, or -1.
func closingBrace(text string, from int) int {
	depth := 1
	for i := from; i < len(text); i++ {
		switch {
		case strings.HasPrefix(text[i:], "${"):
			depth++
			i++
		case text[i] == '}':
			depth--
			if depth == 0 {
				return i
			}
		}
	}
	return -1
}

// cutOutsidePlaceholders splits "key:default" at the first ":" that is not
// inside a nested placeholder.
func cutOutsidePlaceholders(inside string) (string, string, bool) {
	depth := 0
	for i := 0; i < len(inside); i++ {
		switch {
		case strings.HasPrefix(inside[i:], "${"):
			depth++
			i++
		case inside[i] == '}':
			depth--
		case inside[i] == ':' && depth == 0:
			return inside[:i], inside[i+1:], true
		}
	}
	return inside, "", false
}
