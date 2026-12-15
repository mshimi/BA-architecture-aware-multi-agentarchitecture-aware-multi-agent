package loader

import (
	"go/token"
	"path/filepath"
)

// Position returns the file (relative to the root) and line of a position.
func (p *Program) Position(pos token.Pos) (string, int) {
	position := p.Fset.Position(pos)
	relative, err := filepath.Rel(p.Project.Root, position.Filename)
	if err != nil {
		return position.Filename, position.Line
	}
	return filepath.ToSlash(relative), position.Line
}
