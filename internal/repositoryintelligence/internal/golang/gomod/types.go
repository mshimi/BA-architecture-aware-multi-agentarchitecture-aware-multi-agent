package gomod

import (
	"errors"
)

// ErrNoGoProject is returned when a folder has neither go.mod nor go.work.
var ErrNoGoProject = errors.New("golang: no go.mod or go.work found")

// Project is the general information about a Go project, read from its
// go.mod (or go.work) and its folder layout.
type Project struct {
	Root      string // as given by the caller
	BuildFile string // "go.mod" or "go.work"

	// Mods are the Go modules of the project: one for a go.mod, one per
	// "use" line of a go.work.
	Mods []Mod

	SourceFiles []string // .go files without tests, relative to Root, with forward slashes
	TestFiles   []string // _test.go files
}

// Mod is one Go module: a folder with a go.mod file.
type Mod struct {
	Dir       string // relative to the project root; "." for the root
	Path      string // the module path, e.g. "github.com/shop/api"
	GoVersion string // e.g. "1.22"
	Requires  []Require
}

// Require is a module that a go.mod depends on.
type Require struct {
	Path     string
	Version  string
	Indirect bool // marked "// indirect": needed only by other dependencies
}
