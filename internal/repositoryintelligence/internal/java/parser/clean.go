package parser

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// blankCommentsAndLiterals returns the source with every comment, string
// literal, text block and character literal replaced by spaces. Newlines are
// kept, so line numbers stay correct. After this step a "{" or the word
// "class" can only be real code.
func blankCommentsAndLiterals(src string) string {
	return blankCode(src, true)
}

// blankComments returns the source with only the comments replaced by
// spaces. Text read from it is the code as written, literals included, but
// never a comment: a Javadoc between two record components is not a
// component.
func blankComments(src string) string {
	return blankCode(src, false)
}

// blankCode blanks the comments, and the literals too when literals is set.
func blankCode(src string, literals bool) string {
	out := []byte(src)
	n := len(src)
	i := 0

	for i < n {
		end := i
		switch {
		case strings.HasPrefix(src[i:], "//"):
			end = strings.IndexByte(src[i:], '\n')
			if end == -1 {
				end = n
			} else {
				end = i + end
			}

		case strings.HasPrefix(src[i:], "/*"):
			end = strings.Index(src[i+2:], "*/")
			if end == -1 {
				end = n
			} else {
				end = i + 2 + end + 2
			}

		case strings.HasPrefix(src[i:], `"""`):
			end = lexical.EndOfTextBlock(src, i+3)

		case src[i] == '"':
			end = lexical.EndOfQuoted(src, i+1, '"')

		case src[i] == '\'':
			end = lexical.EndOfQuoted(src, i+1, '\'')

		default:
			i++
			continue
		}

		isComment := strings.HasPrefix(src[i:], "//") || strings.HasPrefix(src[i:], "/*")
		if !isComment && !literals {
			i = end // a literal that is kept
			continue
		}
		blank(out, i, end)
		i = end
	}
	return string(out)
}

// blank replaces out[from:to] with spaces, keeping newlines.
func blank(out []byte, from, to int) {
	if to > len(out) {
		to = len(out)
	}
	for i := from; i < to; i++ {
		if out[i] != '\n' {
			out[i] = ' '
		}
	}
}
