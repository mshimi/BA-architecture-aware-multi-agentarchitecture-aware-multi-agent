package lexical

import (
	"strings"
)

// SplitLastCall splits "a.b(x).c(y)" into the receiver "a.b(x)" and the
// name "c" of the last call; "c(y)" gives "" and "c".
func SplitLastCall(text string) (string, string) {
	text = strings.TrimSpace(text)
	if !strings.HasSuffix(text, ")") {
		return "", ""
	}
	depth := 0
	open := -1
	for i := len(text) - 1; i >= 0; i-- {
		switch text[i] {
		case ')':
			depth++
		case '(':
			depth--
			if depth == 0 {
				open = i
			}
		}
		if open != -1 {
			break
		}
	}
	if open <= 0 {
		return "", ""
	}
	head := strings.TrimSpace(text[:open])
	if end := strings.LastIndex(head, ">"); end != -1 && strings.HasSuffix(head[:end+1], ">") && strings.Contains(head, ".<") {
		head = head[:strings.LastIndex(head, ".<")] + "." + head[end+1:] // a.<T>m( -> a.m(
	}
	dot := strings.LastIndex(head, ".")
	if dot == -1 {
		return "", head
	}
	return strings.TrimSpace(head[:dot]), strings.TrimSpace(head[dot+1:])
}
