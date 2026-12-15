package appmodule

import (
	"strings"
)

// Of returns the index of the module a package or type belongs to:
// the module with the longest base package that contains the name. It works
// for both "com.shop.order.internal" and "com.shop.order.Order".
func Of(modules []Module, name string) (int, bool) {
	best := -1
	for i, module := range modules {
		inside := name == module.BasePackage || strings.HasPrefix(name, module.BasePackage+".")
		if inside && (best == -1 || len(module.BasePackage) > len(modules[best].BasePackage)) {
			best = i
		}
	}
	return best, best != -1
}
