package lexical

func StartsLowercase(text string) bool {
	return text != "" && text[0] >= 'a' && text[0] <= 'z'
}
