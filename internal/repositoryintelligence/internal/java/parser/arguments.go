package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// singleQuote starts a char literal such as ',' that must not end an argument.
const singleQuote = '\''

// maxArgumentLength keeps argument and initializer texts short; only
// short expressions such as URLs are of interest.
const maxArgumentLength = 300

// firstArgument returns the raw text of the first argument of the call
// whose "(" is at tokens[open]: post(BASE + "/" + id, x) -> BASE + "/" + id.
// It reads the original source, because the cleaned tokens have no strings.
func (p *parser) firstArgument(open int) string {
	if tokenAt(p.tokens, open) != "(" {
		return ""
	}
	return shortExpression(p.source, p.tokens[open].offset+1, ",)")
}

// arguments returns the arguments of the call whose "(" is at index open,
// as written: post(url + "/x", body) gives [url + "/x", body]. An argument
// too long to be useful is "".
func (p *parser) arguments(open int) []string {
	if tokenAt(p.tokens, open) != "(" {
		return nil
	}
	var args []string
	start := p.tokens[open].offset + 1
	for len(args) < maxArguments {
		end := endOfExpression(p.source, start, ",)")
		if end >= len(p.source) {
			break
		}
		text := strings.TrimSpace(p.source[start:end])
		if text == "" && p.source[end] == ')' && len(args) == 0 {
			return nil // no arguments
		}
		if len(text) > maxArgumentLength {
			if strings.HasPrefix(text, `"`) {
				text = `""` // a long string or text block: still known to be a String
			} else {
				text = ""
			}
		}
		args = append(args, text)
		if p.source[end] == ')' {
			break
		}
		start = end + 1
	}
	return args
}

// maxArguments limits how many arguments of one call are kept.
const maxArguments = 12

// shortExpression returns the text from start up to the first stop
// character outside brackets and strings, or "" when it is longer than
// maxArgumentLength. Only that many characters are scanned.
func shortExpression(source string, start int, stops string) string {
	limit := min(len(source), start+maxArgumentLength+1)
	end := endOfExpression(source[:limit], start, stops)
	if end == limit && limit < len(source) {
		return "" // too long to be useful
	}
	return strings.TrimSpace(source[start:end])
}

// endOfExpression returns the index of the first character in stops that
// is not inside (), [], {} or a string. It returns len(source) if none.
func endOfExpression(source string, i int, stops string) int {
	depth := 0
	for i < len(source) {
		c := source[i]
		switch {
		case strings.HasPrefix(source[i:], `"""`):
			i = lexical.EndOfTextBlock(source, i+3) // a text block may hold commas and quotes
			continue
		case c == '"' || c == singleQuote:
			i = lexical.EndOfQuoted(source, i+1, c)
			continue
		case c == '(' || c == '[' || c == '{':
			depth++
		case c == ')' || c == ']' || c == '}':
			if depth == 0 && strings.IndexByte(stops, c) != -1 {
				return i
			}
			depth--
		case depth == 0 && strings.IndexByte(stops, c) != -1:
			return i
		}
		i++
	}
	return len(source)
}
