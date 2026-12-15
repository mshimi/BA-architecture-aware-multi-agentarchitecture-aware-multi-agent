package events

import (
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// publishingMethods publish the object created next to them as an event.
var publishingMethods = map[string]bool{
	"publishEvent":  true, // ApplicationEventPublisher
	"registerEvent": true, // AbstractAggregateRoot (Spring Data)
}

// Publishes is true when a method calls publishEvent or registerEvent.
func Publishes(method syntax.Method) bool {
	for _, call := range method.Calls {
		if publishingMethods[call.Name] {
			return true
		}
	}
	return false
}
