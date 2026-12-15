package lexical

import (
	"strings"
)

// BaseTypeName returns the type without type arguments and array marks:
// "List<Order>" -> "List", "Order[]" -> "Order", "String..." -> "String".
func BaseTypeName(typeText string) string {
	name, _, _ := strings.Cut(typeText, "<")
	name = strings.TrimSuffix(strings.TrimSpace(name), "...")
	name = strings.TrimRight(name, "[] ")
	return strings.TrimSpace(name)
}
