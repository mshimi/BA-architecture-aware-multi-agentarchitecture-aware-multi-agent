package parser

import (
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// token is one word or one symbol of the source, with its line number and
// its byte position. Cleaning keeps the length of the source, so the
// position is valid in the original source too.
type token struct {
	text   string
	line   int
	offset int
}

// tokenize splits cleaned source (no comments, no literals) into
// identifiers and single-character symbols. Numbers are dropped because
// the reader never needs them.
func tokenize(src string) []token {
	var tokens []token
	line := 1
	i := 0

	for i < len(src) {
		c := src[i]
		switch {
		case c == '\n':
			line++
			i++

		case c == ' ' || c == '\t' || c == '\r' || c == '\f':
			i++

		case lexical.IsIdentStart(c):
			j := i
			for j < len(src) && lexical.IsIdentPart(src[j]) {
				j++
			}
			tokens = append(tokens, token{text: src[i:j], line: line, offset: i})
			i = j

		case c >= '0' && c <= '9':
			j := i
			for j < len(src) && (lexical.IsIdentPart(src[j]) || src[j] == '.') {
				j++
			}
			i = j

		default:
			tokens = append(tokens, token{text: string(c), line: line, offset: i})
			i++
		}
	}
	return tokens
}
