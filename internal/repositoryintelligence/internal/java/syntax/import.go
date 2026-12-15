package syntax

import (
	"strings"
)

// TypeName returns the type an import refers to:
//
//	import com.shop.Order;                 -> com.shop.Order
//	import static com.shop.Order.create;   -> com.shop.Order
//	import static com.shop.Order.*;        -> com.shop.Order
//	import com.shop.*;                     -> com.shop.* (a package, not a type)
func (i Import) TypeName() string {
	if i.Static && !i.Wildcard {
		return i.Name[:strings.LastIndex(i.Name, ".")]
	}
	if i.Static && i.Wildcard {
		return strings.TrimSuffix(i.Name, ".*")
	}
	return i.Name
}
