package endpoints

import (
	"go/ast"
	"go/types"
	"path"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
	"multi_agent/internal/repositoryintelligence/internal/httppath"
)

// RouteMethods are router methods named after one HTTP method:
// gin r.GET, echo e.POST, chi r.Get, ...
var RouteMethods = map[string]string{
	"GET": "GET", "Get": "GET",
	"POST": "POST", "Post": "POST",
	"PUT": "PUT", "Put": "PUT",
	"DELETE": "DELETE", "Delete": "DELETE",
	"PATCH": "PATCH", "Patch": "PATCH",
	"HEAD": "HEAD", "Head": "HEAD",
	"OPTIONS": "OPTIONS", "Options": "OPTIONS",
	"CONNECT": "CONNECT", "Connect": "CONNECT",
	"TRACE": "TRACE", "Trace": "TRACE",
	"Any": httppath.AnyMethod,
}

// methodFirst are router methods that take the HTTP method as the first
// argument: gin r.Handle("GET", path, h), echo e.Add, chi r.Method.
var methodFirst = map[string]bool{"Handle": true, "Add": true, "Method": true, "MethodFunc": true}

// pathOnly are router methods without an HTTP method: net/http
// mux.HandleFunc("/x", h) (or Go 1.22 "GET /x"), gorilla r.HandleFunc.
var pathOnly = map[string]bool{"Handle": true, "HandleFunc": true}

// groupMethods add a prefix to a router: gin and echo Group, gorilla
// PathPrefix.
var groupMethods = map[string]bool{"Group": true, "PathPrefix": true, "Prefix": true}

// sameRouterMethods return the router they are called on: chi With,
// gorilla Subrouter.
var sameRouterMethods = map[string]bool{"With": true, "Subrouter": true}

// ginPath is the import path of Gin. Gin takes middlewares before the
// handler, so the handler is its last argument; every other router takes
// the handler right after the path.
const ginPath = "github.com/gin-gonic/gin"

// orRoot is a list of prefixes, or the root when nothing is known.
func orRoot(prefixes []string) []string {
	if len(prefixes) == 0 {
		return []string{""}
	}
	return prefixes
}

// variableObject returns the variable an identifier or selector names.
func variableObject(pkg *loader.Package, expression ast.Expr) types.Object {
	switch e := expression.(type) {
	case *ast.Ident:
		if variable, ok := pkg.Info.Uses[e].(*types.Var); ok {
			return variable
		}
	case *ast.SelectorExpr:
		if selection, found := pkg.Info.Selections[e]; found {
			if variable, ok := selection.Obj().(*types.Var); ok {
				return variable
			}
		}
	}
	return nil
}

// splitPattern reads a Go 1.22 net/http pattern: "POST /orders" is the
// method POST and the path /orders. A host in the pattern is dropped.
func splitPattern(method, pattern string) (string, string) {
	if before, after, found := strings.Cut(pattern, " "); found && isHTTPMethod(before) {
		method, pattern = before, strings.TrimSpace(after)
	}
	if !strings.HasPrefix(pattern, "/") && strings.Contains(pattern, "/") {
		pattern = pattern[strings.Index(pattern, "/"):] // "example.com/x" -> "/x"
	}
	return method, pattern
}

// joinPath joins a router prefix and a route path.
func joinPath(prefix, routePath string) string {
	joined := "/" + strings.Trim(prefix, "/") + "/" + strings.TrimLeft(routePath, "/")
	joined = path.Clean(joined)
	if strings.HasSuffix(routePath, "/") && joined != "/" {
		joined += "/" // gin and echo tell "/x" from "/x/"
	}
	return joined
}

func combinePaths(prefixes, suffixes []string) []string {
	var result []string
	for _, prefix := range prefixes {
		for _, suffix := range suffixes {
			result = appendOnce(result, strings.TrimSuffix(joinPath(prefix, suffix), "/"))
		}
	}
	return result
}

func isHTTPMethod(word string) bool {
	switch word {
	case "GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "CONNECT", "OPTIONS", "TRACE":
		return true
	}
	return false
}

func allHTTPMethods(words []string) bool {
	for _, word := range words {
		if !isHTTPMethod(word) && word != httppath.AnyMethod {
			return false
		}
	}
	return len(words) > 0
}

// importsPath is true when the file of a function imports a package.
func importsPath(fn loader.Func, importPath string) bool {
	program := fn.Pkg
	for _, file := range program.Files {
		if file.Path != fn.File {
			continue
		}
		for _, spec := range file.Syntax.Imports {
			if strings.Trim(spec.Path.Value, `"`) == importPath {
				return true
			}
		}
	}
	return false
}

func appendOnce(list []string, values ...string) []string {
	for _, value := range values {
		found := false
		for _, existing := range list {
			if existing == value {
				found = true
				break
			}
		}
		if !found {
			list = append(list, value)
		}
	}
	return list
}
