package callgraph

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// LibraryReceiver returns the full name of the library type a call is made
// on, when the receiver is a field, parameter or local variable of a type
// the project does not declare: jdbc.query(...) with JdbcTemplate jdbc gives
// "org.springframework.jdbc.core.JdbcTemplate". Types of the JDK itself
// (java.*: collections, streams, time) are left out, because they say
// nothing about what the code works with. It is "" when the type is not
// known for sure.
func (g *CallGraph) LibraryReceiver(typeName string, method syntax.Method, call syntax.Call) string {
	receiver := strings.TrimPrefix(call.Receiver, "this.")
	if call.Kind != syntax.CallMethod || receiver == "" || receiver == "this" || receiver == syntax.ChainedReceiver || !lexical.StartsLowercase(receiver) {
		return ""
	}
	written, context := g.genericTypeOf(typeName, method, receiver, call.Line, 0)
	if written == "" || context == "" {
		return ""
	}
	base := withoutTypeArguments(written)
	if strings.HasSuffix(base, "]") || objectMethods[call.Name] {
		return "" // a method of an array or of Object (clone, getClass, ...)
	}
	if g.ResolveType(context, base) != "" {
		return "" // a project type
	}
	full := g.libraryTypeName(context, base)
	if full == "" || strings.HasPrefix(full, "java.") {
		return ""
	}
	return full
}
