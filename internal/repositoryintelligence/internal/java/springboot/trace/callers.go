package trace

import (
	"sort"

	"multi_agent/internal/repositoryintelligence/internal/java/springboot/events"
)

// callersOf returns the steps that lead to a method:
//   - methods that call it, also through an interface or supertype it
//     implements (the call is written against that type);
//   - for a listener, the methods that publish its event or a subtype of it.
func (t *Tracer) callersOf(typeName, methodName string) []Step {
	var result []Step

	for _, writtenType := range t.graph.TypeAndSupertypes(typeName) {
		for _, ref := range t.callers[writtenType+"."+methodName] {
			step := Step{Kind: StepCaller, Type: ref.Type, Name: ref.Method, CallLine: ref.Line}
			if writtenType != typeName {
				step.Through = writtenType
			}
			result = append(result, step)
		}
	}

	for _, handled := range t.handledEvents(typeName, methodName) {
		for _, eventType := range sortedKeys(t.publishers) {
			if !contains(t.graph.TypeAndSupertypes(eventType), handled) {
				continue
			}
			for _, ref := range t.publishers[eventType] {
				result = append(result, Step{Kind: StepPublisher, Type: ref.Type, Name: ref.Method, CallLine: ref.Line, Through: eventType})
			}
		}
	}
	return result
}

// handledEvents returns the event types a method listens to: the first
// parameter of a listener method. Empty for other methods.
func (t *Tracer) handledEvents(typeName, methodName string) []string {
	var handled []string
	for _, method := range t.graph.MethodsNamed(typeName, methodName) {
		if !events.IsListener(method) {
			continue
		}
		params := method.Params()
		if len(params) == 0 {
			continue
		}
		if eventType := t.graph.ResolveType(typeName, params[0].Type); eventType != "" {
			handled = append(handled, eventType)
		}
	}
	return handled
}

func sortedKeys(m map[string][]events.MethodRef) []string {
	keys := make([]string, 0, len(m))
	for key := range m {
		keys = append(keys, key)
	}
	sort.Strings(keys)
	return keys
}

func contains(list []string, value string) bool {
	for _, item := range list {
		if item == value {
			return true
		}
	}
	return false
}
