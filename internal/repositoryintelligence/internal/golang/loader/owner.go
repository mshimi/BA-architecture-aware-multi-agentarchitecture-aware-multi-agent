package loader

// Owner returns the name of what the function belongs to: the qualified
// type of a method ("github.com/shop/order.Service") or the package of a
// function ("github.com/shop/order").
func (f Func) Owner() string {
	if f.Receiver == "" {
		return f.Package
	}
	return f.Package + "." + f.Receiver
}
