package dependencies

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// importedType returns the type an import refers to.
//
//	import com.shop.Order;                 -> com.shop.Order
//	import static com.shop.Order.create;   -> com.shop.Order
//	import com.shop.*;                     -> com.shop.* (a package, not a type)
func importedType(imported syntax.Import) string {
	if imported.Static && !imported.Wildcard {
		lastDot := strings.LastIndex(imported.Name, ".")
		return imported.Name[:lastDot]
	}
	if imported.Static && imported.Wildcard {
		return strings.TrimSuffix(imported.Name, ".*") // import static com.shop.Order.*
	}
	return imported.Name
}
