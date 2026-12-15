// Package springmodulith is the analyzer for Java projects that follow the
// Spring Modulith conventions.
//
// Everything is read from the source code in Go, no JVM is needed. The java
// folders read the files; the folders below apply the conventions that
// Spring Modulith itself uses:
//
//	config        the project and its module detection strategy
//	              (spring.modulith.detection-strategy)
//	discovery     modules: direct subpackages of the base package, or the
//	              packages annotated with @ApplicationModule; their settings
//	              from package-info.java (type = OPEN, allowedDependencies)
//	exposed       the types a module offers to others, @NamedInterface
//	dependencies  imports and calls that cross module boundaries
//	kinds         how a dependency is used (component, event listener, entity)
//	violations    cycles, access to internals, forbidden dependencies
//	appmodule     the types all of them share: Module, Dependency, Reference
//	fixtures      helpers for the tests
//
// This folder ties the steps together behind model.Analyzer and shows the
// result through the model interfaces.
package springmodulith
