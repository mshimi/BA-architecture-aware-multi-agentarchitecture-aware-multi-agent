package dependencies

import (
	"multi_agent/internal/repositoryintelligence/internal/java/naming"
	"multi_agent/internal/repositoryintelligence/internal/java/springmodulith/appmodule"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// addQualifiedNames adds the types a module uses by writing their full
// name instead of importing them: a field of type
// com.shop.payment.internal.Gateway, a listener parameter of type
// com.shop.payment.PaymentEvent, a type argument. Spring Modulith reads the
// compiled classes and sees these uses; the imports do not show them. A
// name resolved any other way (import, same package, wildcard import) is
// covered by the imports already.
func addQualifiedNames(modules []appmodule.Module, files []syntax.File, known map[string]bool) {
	for _, file := range files {
		source, ok := appmodule.Of(modules, file.Package)
		if !ok {
			continue
		}
		for _, use := range file.Names {
			typeName, via := naming.Resolve(use.Name, file, known)
			if via != naming.ViaFullName {
				continue
			}
			target, ok := appmodule.Of(modules, typeName)
			if !ok || target == source {
				continue
			}
			addReferenceOnce(&modules[source], modules[target].Name, appmodule.Reference{File: file.Path, Line: use.Line, Type: typeName})
		}
	}
}

// knownTypes lists the qualified names of every type in the project.
func knownTypes(files []syntax.File) map[string]bool {
	known := map[string]bool{}
	for _, file := range files {
		for _, typ := range file.Types {
			known[typ.QualifiedName] = true
		}
	}
	return known
}
