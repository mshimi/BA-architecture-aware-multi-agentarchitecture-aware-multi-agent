// Package gomodules finds the modules of a Go project and checks their
// rules. A module is a folder with its own internal/ folder: the Go
// compiler lets only that folder's code import what lies below internal/,
// so the folder has a real boundary (e.g. ms/auth with ms/auth/internal).
//
//	discovery   the modules and the dependencies between them
//	violations  cycles and access to the internals of another module
package gomodules
