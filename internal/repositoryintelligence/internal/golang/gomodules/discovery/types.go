package discovery

// Module is a part of the project with its own internal/ folder.
type Module struct {
	Name         string // the folder, relative to the project root, e.g. "ms/auth"
	BasePackage  string // the import path of the folder
	Dependencies []Dependency
	ExposedTypes []string // exported types outside internal/, e.g. "github.com/shop/ms/auth.Service"
	Packages     []string // import paths of its packages
}

// Dependency says that a module uses another module.
type Dependency struct {
	Target     string      // name of the module that is used
	References []Reference // where the use happens
}

// Reference is one import of a package of another module.
type Reference struct {
	File    string
	Line    int
	Package string // the imported package
}
