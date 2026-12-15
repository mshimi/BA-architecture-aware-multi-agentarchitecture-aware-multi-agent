package events

// MethodRef points to a method, with the line where it calls (or
// publishes) something, when that matters.
type MethodRef struct {
	Type   string
	Method string
	Line   int

	// StartLine picks one overload: listeners are often all named "on",
	// one per event type. 0 means every method with that name.
	StartLine int
}
