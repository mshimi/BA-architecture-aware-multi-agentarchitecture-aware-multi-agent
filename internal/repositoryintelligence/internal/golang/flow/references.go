package flow

import (
	"go/ast"
	"go/types"
	"strings"
)

// resolveReferences resolves URL references against base URLs, as
// base.Parse(ref) does: "/x" replaces the path, "./x" and "x" go below the
// base. A base is taken as a folder ("http://host/api" + "./users" gives
// "http://host/api/users"), the way API clients use their server URL.
func resolveReferences(bases, references []string) []string {
	var result []string
	for _, base := range bases {
		for _, reference := range references {
			switch {
			case strings.Contains(reference, "://"):
				result = appendValues(result, []string{reference})
			case strings.HasPrefix(reference, "/"):
				result = appendValues(result, []string{hostOf(base) + reference})
			default:
				result = appendValues(result, []string{strings.TrimSuffix(base, "/") + "/" + strings.TrimPrefix(reference, "./")})
			}
		}
	}
	return result
}

// hostOf returns the scheme and host of a URL: "http://h:80/api" gives
// "http://h:80"; a text without "://" gives "".
func hostOf(url string) string {
	_, after, found := strings.Cut(url, "://")
	if !found {
		return ""
	}
	if slash := strings.Index(after, "/"); slash != -1 {
		return url[:len(url)-len(after)+slash]
	}
	return url
}

// selfLast orders sources so that the ones mentioning the variable come
// last.
func selfLast(sources []Source, object types.Object) []Source {
	var others, self []Source
	for _, source := range sources {
		if mentions(source, object) {
			self = append(self, source)
		} else {
			others = append(others, source)
		}
	}
	return append(others, self...)
}

// mentions is true when an expression uses the variable.
func mentions(source Source, object types.Object) bool {
	found := false
	ast.Inspect(source.Expr, func(node ast.Node) bool {
		if ident, ok := node.(*ast.Ident); ok && source.Pkg.Info.Uses[ident] == object {
			found = true
		}
		return !found
	})
	return found
}
