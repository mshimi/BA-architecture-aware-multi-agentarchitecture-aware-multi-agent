package parser

// closingAngle returns the index of the ">" that closes the "<" at index
// open, or -1.
func closingAngle(tokens []token, open int) int {
	depth := 0
	for j := open; j < len(tokens); j++ {
		switch tokens[j].text {
		case "<":
			depth++
		case ">":
			depth--
			if depth == 0 {
				return j
			}
		case ";", "{", "}", "(", ")":
			return -1
		}
	}
	return -1
}

// matchingAngle returns the index of the "<" that the ">" at index close
// belongs to, or -1.
func matchingAngle(tokens []token, close int) int {
	depth := 0
	for j := close; j >= 0; j-- {
		switch tokens[j].text {
		case ">":
			depth++
		case "<":
			depth--
			if depth == 0 {
				return j
			}
		case ";", "{", "}", "(", ")":
			return -1
		}
	}
	return -1
}

// matchingOpen returns the index of the "(" that the ")" at index close
// belongs to, or -1.
func matchingOpen(tokens []token, close int) int {
	depth := 0
	for j := close; j >= 0; j-- {
		switch tokens[j].text {
		case ")":
			depth++
		case "(":
			depth--
			if depth == 0 {
				return j
			}
		}
	}
	return -1
}

// indexOfClosing returns the index of the token that closes the group
// opened at tokens[i], or the last index if it is never closed.
func indexOfClosing(tokens []token, i int, opening, closing string) int {
	level := 0
	for ; i < len(tokens); i++ {
		switch tokens[i].text {
		case opening:
			level++
		case closing:
			level--
			if level == 0 {
				return i
			}
		}
	}
	return len(tokens) - 1
}

// tokenAt returns the token text at i, or "" outside the slice.
func tokenAt(tokens []token, i int) string {
	if i < 0 || i >= len(tokens) {
		return ""
	}
	return tokens[i].text
}
