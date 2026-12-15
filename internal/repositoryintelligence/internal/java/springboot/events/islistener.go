package events

import (
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

// listenerAnnotations mark methods that handle an event; the event type is
// their first parameter.
var listenerAnnotations = map[string]bool{
	"EventListener":              true,
	"TransactionalEventListener": true,
	"ApplicationModuleListener":  true,
}

func IsListener(method syntax.Method) bool {
	for _, annotation := range method.Annotations {
		if listenerAnnotations[lexical.LastPart(annotation.Name)] {
			return true
		}
	}
	return false
}
