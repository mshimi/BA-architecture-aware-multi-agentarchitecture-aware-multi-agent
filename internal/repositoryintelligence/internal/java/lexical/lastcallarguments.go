package lexical

import (
	"strings"
)

// LastCallArguments returns the text between the parentheses of the last
// call in an expression: "a.map(o -> o.b())" gives "o -> o.b()".
func LastCallArguments(expression string) string {
	if !strings.HasSuffix(expression, ")") {
		return ""
	}
	depth := 0
	for i := len(expression) - 1; i >= 0; i-- {
		switch expression[i] {
		case ')':
			depth++
		case '(':
			depth--
			if depth == 0 {
				return expression[i+1 : len(expression)-1]
			}
		}
	}
	return ""
}
