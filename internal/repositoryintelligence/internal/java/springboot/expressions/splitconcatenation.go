package expressions

// backslash escapes the next character inside a string.
const backslash = byte(92)

// SplitConcatenation splits a string expression at the "+" signs that are
// not inside quotes or brackets: BASE + "/" + id -> [BASE, "/", id].
func SplitConcatenation(expression string) []string {
	var parts []string
	depth := 0
	inQuotes := false
	start := 0
	for i := 0; i < len(expression); i++ {
		switch c := expression[i]; {
		case c == backslash && inQuotes:
			i++ // skip the escaped character
		case c == '"':
			inQuotes = !inQuotes
		case inQuotes:
			// inside a string
		case c == '(' || c == '[' || c == '{':
			depth++
		case c == ')' || c == ']' || c == '}':
			depth--
		case c == '+' && depth == 0:
			parts = append(parts, expression[start:i])
			start = i + 1
		}
	}
	return append(parts, expression[start:])
}
