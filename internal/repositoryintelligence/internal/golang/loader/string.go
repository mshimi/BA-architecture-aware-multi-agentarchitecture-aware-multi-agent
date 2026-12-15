package loader

import (
	"fmt"
)

// String describes the program for logs.
func (p *Program) String() string {
	files := 0
	for _, pkg := range p.Packages {
		files += len(pkg.Files)
	}
	return fmt.Sprintf("%d packages, %d files, %d type errors", len(p.Packages), files, p.Errors)
}
