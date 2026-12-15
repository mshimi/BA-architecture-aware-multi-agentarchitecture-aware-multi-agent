package repositoryintelligence

import (
	"fmt"
	"slices"
	"strings"
)

// scope is a Scope with the module resolved to its base package.
type scope struct {
	Scope
	modulePackage string
}

// resolveScope looks up the module of a scope.
func (e *engine) resolveScope(s Scope) (scope, error) {
	result := scope{Scope: s}
	if s.Module == "" {
		return result, nil
	}
	for _, module := range e.knowledge.Modules() {
		if module.Name() == s.Module {
			result.modulePackage = module.BasePackage()
			return result, nil
		}
	}
	return scope{}, fmt.Errorf("%w: %q", ErrUnknownModule, s.Module)
}

// contains reports whether a type in a file lies in the scope. An empty
// scope contains everything.
func (s scope) contains(typeName, file string) bool {
	if s.modulePackage != "" && !inPackage(typeName, s.modulePackage) {
		return false
	}
	if s.Package != "" && !inPackage(typeName, s.Package) {
		return false
	}
	if s.Type != "" && !isType(typeName, s.Type) {
		return false
	}
	if s.File != "" && !inFile(file, s.File) {
		return false
	}
	return true
}

// inPackage: "com.shop.order.OrderService" is in "com.shop.order" and in
// "com.shop", but not in "com.shop.ord". Go names a package by its import
// path: "example.com/shop/order.Service", the package of a function
// "example.com/shop/order" itself, and "example.com/shop/order/web" below
// it are all in "example.com/shop/order".
func inPackage(typeName, pkg string) bool {
	return typeName == pkg || strings.HasPrefix(typeName, pkg+".") || strings.HasPrefix(typeName, pkg+"/")
}

// isType compares a qualified type name with a simple or qualified name.
func isType(typeName, name string) bool {
	return typeName == name || strings.HasSuffix(typeName, "."+name)
}

// inFile: "src/main/java/com/shop/OrderService.java" is in
// "OrderService.java", in "com/shop/OrderService.java" and in the folder
// "src/main/java/com/shop".
func inFile(file, name string) bool {
	name = strings.Trim(strings.ReplaceAll(name, `\`, "/"), "/")
	return file == name || strings.HasSuffix(file, "/"+name) || strings.HasPrefix(file, name+"/")
}

// hasKind reports whether a kind passes the filter. No kinds pass all.
func hasKind(kinds []string, kind string) bool {
	return len(kinds) == 0 || slices.Contains(kinds, kind)
}

// withinDepth reports whether a level passes the filter. 0 passes all.
func withinDepth(depth, level int) bool {
	return depth == 0 || level <= depth
}
