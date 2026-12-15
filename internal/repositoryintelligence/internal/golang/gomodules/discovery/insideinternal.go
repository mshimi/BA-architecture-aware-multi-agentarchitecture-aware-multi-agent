package discovery

import (
	"strings"
)

// InsideInternal is true for a package below the module's own internal/.
func InsideInternal(module Module, importPath string) bool {
	internal := module.BasePackage + "/internal"
	return importPath == internal || strings.HasPrefix(importPath, internal+"/")
}
