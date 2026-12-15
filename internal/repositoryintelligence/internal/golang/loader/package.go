package loader

// Package returns the project package with the import path.
func (p *Program) Package(importPath string) (*Package, bool) {
	pkg, found := p.byPath[importPath]
	return pkg, found
}
