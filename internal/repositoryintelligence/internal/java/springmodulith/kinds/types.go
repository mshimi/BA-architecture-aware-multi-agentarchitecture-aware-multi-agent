package kinds

// The kinds of a dependency, as Spring Modulith names them (in lower case).
const (
	Default       = "default"        // any other use of a type
	UsesComponent = "uses_component" // a Spring bean injected into a component
	EventListener = "event_listener" // an event type a listener method takes
	Entity        = "entity"         // a JPA entity of the other module
)
