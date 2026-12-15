package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// Methods returns every method written in the production code; record
// accessors and Lombok methods are left out.
func (c *Code) Methods() []model.Method {
	var methods []model.Method
	for _, file := range c.files {
		for _, typ := range file.Types {
			for _, method := range typ.Methods {
				if method.Implicit {
					continue // a record accessor or a Lombok method: not written code
				}
				methods = append(methods, model.Method{
					Type:       typ.QualifiedName,
					Name:       method.Name,
					Kind:       method.Kind,
					Parameters: method.Parameters,
					ReturnType: method.ReturnType,
					File:       file.Path,
					StartLine:  method.StartLine,
					EndLine:    method.EndLine,
				})
			}
		}
	}
	return methods
}
