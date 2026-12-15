package loader

import (
	"bytes"
	"go/ast"
	"go/printer"
)

// FieldsText prints a parameter or result list as written, without the
// parentheses of a parameter list.
func (p *Program) FieldsText(fields *ast.FieldList) string {
	if fields == nil || len(fields.List) == 0 {
		return ""
	}
	var buffer bytes.Buffer
	for i, field := range fields.List {
		if i > 0 {
			buffer.WriteString(", ")
		}
		for j, name := range field.Names {
			if j > 0 {
				buffer.WriteString(", ")
			}
			buffer.WriteString(name.Name)
		}
		if len(field.Names) > 0 {
			buffer.WriteString(" ")
		}
		buffer.WriteString(p.text(field.Type))
	}
	return buffer.String()
}

// text prints a piece of syntax as it is written.
func (p *Program) text(node ast.Node) string {
	var buffer bytes.Buffer
	if err := printer.Fprint(&buffer, p.Fset, node); err != nil {
		return ""
	}
	return buffer.String()
}
