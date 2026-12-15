package springboot

import "strings"

// FindTypes finds the production types matching a simple name like
// "ProductApi", a partly qualified one like "catalog.ProductApi", or a
// qualified one.
func (c *Code) FindTypes(name string) []string {
	var found []string
	for _, file := range c.files {
		for _, typ := range file.Types {
			if typ.QualifiedName == name || strings.HasSuffix(typ.QualifiedName, "."+name) {
				found = append(found, typ.QualifiedName)
			}
		}
	}
	return found
}
