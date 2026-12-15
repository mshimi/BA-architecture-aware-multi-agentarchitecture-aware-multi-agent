// Package golang groups everything the Repository Intelligence knows about
// Go projects. It reads them with the Go standard library (go/parser and
// go/types). This folder has no code of its own; it only holds this map.
//
// The Go language:
//
//	gomod   the project: go.mod, go.work and the Go files
//	loader  parses and type-checks the packages (Load); functions and types
//	flow    the call graph and the values that flow into variables,
//	        functions and strings
//
// The analyzers, built on the language folders:
//
//	gohttp     the API of a Go backend: endpoints, traces, tests
//	gomodules  modules (folders with internal/) and their rules
//
// Imports go one way: gomodules -> gohttp -> the language folders. The
// language folders never import an analyzer folder.
package golang
