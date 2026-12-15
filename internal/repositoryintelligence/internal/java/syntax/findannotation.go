package syntax

import (
	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

// FindAnnotation finds an annotation by simple name, written with or
// without its package.
func FindAnnotation(annotations []Annotation, name string) (Annotation, bool) {
	for _, annotation := range annotations {
		if lexical.LastPart(annotation.Name) == name {
			return annotation, true
		}
	}
	return Annotation{}, false
}
