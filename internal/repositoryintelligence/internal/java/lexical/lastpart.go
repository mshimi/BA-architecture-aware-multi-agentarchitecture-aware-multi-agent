package lexical

import (
	"strings"
)

// LastPart returns the part after the last dot: "com.shop.Order" -> "Order".
func LastPart(name string) string {
	return name[strings.LastIndex(name, ".")+1:]
}
