package loader

// QualifiedName is the package path and the name: "github.com/shop/order.Service".
func (t TypeDecl) QualifiedName() string {
	return t.Package + "." + t.Name
}
