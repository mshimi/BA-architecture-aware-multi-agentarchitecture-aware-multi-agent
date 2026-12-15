// Package model holds what is shared between the engine and the
// technology analyzers.
//
// The knowledge types are interfaces. Each analyzer keeps its own rich
// data (for example the full Spring Modulith export) and exposes only the
// common questions through these interfaces. The code facts (methods,
// endpoints, traces, tests) are plain structs, see code.go.
package model
