package appmodule

import (
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/endpoints"
)

// Dependency says that a module uses another module.
type Dependency struct {
	Target     string      // name of the module that is used
	References []Reference // where the use happens

	// Kinds says how the module is used, as Spring Modulith tells it:
	// uses_component, event_listener, entity, or default. See package kinds.
	Kinds []string `json:",omitempty"`
}

// Reference is one place in the source where a module uses another one.
type Reference struct {
	File string // relative to the project root
	Line int
	Type string // the imported type, e.g. "com.shop.payment.PaymentService"
}

// NamedInterface is a package of a module that other modules may use,
// declared with @NamedInterface in the package's package-info.java.
type NamedInterface struct {
	Name    string   // e.g. "api"; other modules refer to it as "order::api"
	Package string   // e.g. "com.shop.order.api"
	Types   []string // public types of that package
}

// Module is a Spring Modulith application module.
type Module struct {
	Name        string // identifier: the subpackage name, or the id from @ApplicationModule
	DisplayName string // from @ApplicationModule, or the capitalized name
	BasePackage string // e.g. "com.example.demo.order"

	// Open is true for @ApplicationModule(type = Type.OPEN). Other modules
	// may then use all of its types, internal ones included.
	Open bool

	// DependenciesRestricted is true when @ApplicationModule declares
	// allowedDependencies. Then only AllowedDependencies may be used;
	// an empty list means no dependencies at all.
	DependenciesRestricted bool
	AllowedDependencies    []string // e.g. "shared" or "order::api"

	ExposedTypes    []string         // types other modules may use, see package exposed
	NamedInterfaces []NamedInterface // packages marked @NamedInterface
	Dependencies    []Dependency     // modules this module uses, see package dependencies

	Endpoints []endpoints.Endpoint // HTTP endpoints of the module's controllers

	Files []string // source files of the module, relative to the project root
}
