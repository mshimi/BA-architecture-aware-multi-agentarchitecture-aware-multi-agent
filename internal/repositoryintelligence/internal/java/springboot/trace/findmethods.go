package trace

import (
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/model"
)

// FindMethods finds the methods matching a name like "AddCartItemUseCase.execute"
// or "com.shop.cart.AddCartItemUseCase.execute". Several can match.
func (t *Tracer) FindMethods(name string) []model.MethodRef {
	lastDot := strings.LastIndex(name, ".")
	if lastDot == -1 {
		return nil
	}
	typePart, method := name[:lastDot], name[lastDot+1:]

	var result []model.MethodRef
	for _, typeName := range t.graph.TypeNames() {
		if typeName != typePart && !strings.HasSuffix(typeName, "."+typePart) {
			continue
		}
		if len(t.graph.MethodsNamed(typeName, method)) > 0 {
			result = append(result, model.MethodRef{Type: typeName, Method: method})
		}
	}
	return result
}
