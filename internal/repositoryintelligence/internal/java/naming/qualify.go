package naming

// Qualify builds the qualified name of a type.
func Qualify(pkg, outer, name string) string {
	if outer != "" {
		return outer + "." + name
	}
	if pkg != "" {
		return pkg + "." + name
	}
	return name
}
