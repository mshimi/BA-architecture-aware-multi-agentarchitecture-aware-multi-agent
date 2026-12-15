package properties

import (
	"strings"
)

// PlaceholderPattern turns the placeholders of a written path into open
// segments: "/${base:}/1/book" gives "/{}/1/book". Tests set their own
// values for placeholders (addPlaceholderValue, @TestPropertySource), so a
// test request matches any value there.
func PlaceholderPattern(pattern string) string {
	var result strings.Builder
	for {
		start := strings.Index(pattern, "${")
		if start == -1 {
			result.WriteString(pattern)
			return result.String()
		}
		end := closingBrace(pattern, start+2)
		if end == -1 {
			result.WriteString(pattern)
			return result.String()
		}
		result.WriteString(pattern[:start] + "{}")
		pattern = pattern[end+1:]
	}
}
