package naming

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// Resolve finds the project type a name refers to, and how. It returns ""
// when the name is not a project type (a JDK class, a variable, ...).
func Resolve(name string, file syntax.File, known map[string]bool) (string, string) {
	parts := strings.Split(name, ".")

	// Written with its package: com.erp.crm.enums.DealStage.WON.
	// The longest start of the name that is a type wins.
	if lexical.StartsLowercase(parts[0]) {
		for n := len(parts); n >= 2; n-- {
			candidate := strings.Join(parts[:n], ".")
			if known[candidate] {
				return candidate, ViaFullName
			}
		}
		return "", ""
	}

	// A simple name, resolved like the compiler does.
	simple := parts[0]
	base, via := "", ""

	for _, imported := range file.Imports {
		if !imported.Static && !imported.Wildcard && lexical.LastPart(imported.Name) == simple {
			base, via = imported.Name, ViaImport
		}
	}
	if base == "" && known[Qualify(file.Package, "", simple)] {
		base, via = Qualify(file.Package, "", simple), ViaSamePackage
	}
	if base == "" {
		for _, imported := range file.Imports {
			if imported.Wildcard && !imported.Static {
				candidate := strings.TrimSuffix(imported.Name, "*") + simple
				if known[candidate] {
					base, via = candidate, ViaWildcardImport
				}
			}
		}
	}
	if base == "" || !known[base] {
		return "", ""
	}

	// Order.Line: follow the nested types as far as they exist.
	to := base
	for _, part := range parts[1:] {
		if !known[to+"."+part] {
			break
		}
		to = to + "." + part
	}
	return to, via
}
