package syntax

import (
	"strings"
)

// RawValues is Values with every value as written: "/orders" keeps its
// quotes, and a constant (ApiPaths.ORDERS) or a sum ("/api" + BASE) can
// be told apart from a string.
func (a Annotation) RawValues() map[string][]string {
	arguments := map[string][]string{}

	for _, part := range splitOutsideBraces(a.Arguments) {
		part = strings.TrimSpace(part)
		if part == "" {
			continue
		}

		name := "value"
		value := part
		equals := strings.Index(part, "=")
		quote := strings.Index(part, `"`)
		if equals != -1 && (quote == -1 || equals < quote) {
			name = strings.TrimSpace(part[:equals])
			value = strings.TrimSpace(part[equals+1:])
		}

		// {"a", "b"} is a list; anything else is a single value.
		value = strings.TrimPrefix(value, "{")
		value = strings.TrimSuffix(value, "}")

		values := []string{} // not nil: "allowedDependencies = {}" is declared but empty
		for _, item := range splitOutsideBraces(value) {
			if item = strings.TrimSpace(item); item != "" {
				values = append(values, item)
			}
		}
		arguments[name] = values
	}
	return arguments
}

// splitOutsideBraces splits text at commas that are not inside braces or
// quotes.
func splitOutsideBraces(text string) []string {
	var parts []string
	depth := 0
	inQuotes := false
	start := 0

	for i := 0; i < len(text); i++ {
		switch text[i] {
		case '"':
			inQuotes = !inQuotes
		case '{':
			if !inQuotes {
				depth++
			}
		case '}':
			if !inQuotes {
				depth--
			}
		case ',':
			if !inQuotes && depth == 0 {
				parts = append(parts, text[start:i])
				start = i + 1
			}
		}
	}
	return append(parts, text[start:])
}
