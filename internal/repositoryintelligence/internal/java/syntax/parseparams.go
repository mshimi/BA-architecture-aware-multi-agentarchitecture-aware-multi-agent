package syntax

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// ParseParams splits a raw parameter list, see Params.
func ParseParams(text string) []Param {
	params := []Param{} // not nil: "no parameters" is also an answer
	for _, part := range lexical.SplitParameters(text) {
		words := strings.Fields(withoutAnnotations(part))

		// Drop the "final" modifier; what remains is the type and the name.
		var kept []string
		for _, word := range words {
			if word != "final" {
				kept = append(kept, word)
			}
		}
		if len(kept) < 2 {
			continue
		}
		params = append(params, Param{
			Name: kept[len(kept)-1],
			Type: strings.Join(kept[:len(kept)-1], " "),
		})
	}
	return params
}

// withoutAnnotations removes annotations such as "@Valid" or
// "@PathVariable("id")" from a parameter.
func withoutAnnotations(text string) string {
	var result strings.Builder
	i := 0
	for i < len(text) {
		if text[i] != '@' {
			result.WriteByte(text[i])
			i++
			continue
		}

		// Skip the annotation name, e.g. "@org.x.Valid".
		i++
		for i < len(text) && (lexical.IsIdentPart(text[i]) || text[i] == '.') {
			i++
		}
		// Skip its arguments, if any.
		j := i
		for j < len(text) && text[j] == ' ' {
			j++
		}
		if j < len(text) && text[j] == '(' {
			depth := 0
			for j < len(text) {
				if text[j] == '"' || text[j] == '\'' {
					j = lexical.EndOfQuoted(text, j+1, text[j]) // skip the literal
					continue
				}
				if text[j] == '(' {
					depth++
				}
				if text[j] == ')' {
					depth--
					if depth == 0 {
						j++
						break
					}
				}
				j++
			}
			i = j
		}
	}
	return result.String()
}
