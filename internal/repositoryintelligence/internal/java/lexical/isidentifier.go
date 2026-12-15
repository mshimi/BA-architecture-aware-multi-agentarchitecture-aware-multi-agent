package lexical

// IsIdentifier reports whether the token text is a word, not a symbol.
func IsIdentifier(text string) bool {
	return text != "" && IsIdentStart(text[0])
}
