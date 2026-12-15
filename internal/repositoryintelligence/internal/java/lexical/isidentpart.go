package lexical

func IsIdentPart(c byte) bool {
	return IsIdentStart(c) || c >= '0' && c <= '9'
}
