package lexical

import (
	"strings"
)

// EndOfTextBlock returns the index just after the closing """.
func EndOfTextBlock(src string, i int) int {
	for i < len(src) {
		if src[i] == '\\' {
			i += 2
			continue
		}
		if strings.HasPrefix(src[i:], `"""`) {
			return i + 3
		}
		i++
	}
	return len(src)
}
