package lexical

// EndOfQuoted returns the index just after the closing quote. An
// unterminated literal ends at the line break.
func EndOfQuoted(src string, i int, quote byte) int {
	for i < len(src) {
		switch src[i] {
		case '\\':
			i += 2
		case quote:
			return i + 1
		case '\n':
			return i
		default:
			i++
		}
	}
	return len(src)
}
