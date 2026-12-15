package lexical

import (
	"strings"
)

// SplitParameters splits a parameter list at the commas that separate
// parameters, not at the ones inside <...>, (...), {...} or a string
// literal of an annotation: @Positive(message = "pax >= 1, always").
func SplitParameters(text string) []string {
	var parts []string
	depth := 0
	start := 0
	for i := 0; i < len(text); i++ {
		if strings.HasPrefix(text[i:], `"""`) {
			i = EndOfTextBlock(text, i+3) - 1 // skip the text block
			continue
		}
		if text[i] == '"' || text[i] == '\'' {
			i = EndOfQuoted(text, i+1, text[i]) - 1 // skip the literal
			continue
		}
		switch text[i] {
		case '<', '(', '{':
			depth++
		case '>', ')', '}':
			depth--
		case ',':
			if depth == 0 {
				parts = append(parts, text[start:i])
				start = i + 1
			}
		}
	}
	if strings.TrimSpace(text[start:]) != "" {
		parts = append(parts, text[start:])
	}
	return parts
}
