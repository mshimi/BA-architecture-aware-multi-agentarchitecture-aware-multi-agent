package springboot

import (
	"multi_agent/internal/repositoryintelligence/internal/model"
)

// FindMethods finds the methods matching a name like "OrderService.pay".
func (c *Code) FindMethods(name string) []model.MethodRef {
	return c.tracerOnce().FindMethods(name)
}
