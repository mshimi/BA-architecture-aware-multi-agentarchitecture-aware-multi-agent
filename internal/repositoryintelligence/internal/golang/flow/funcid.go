package flow

import (
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

// FuncID names a function: "pkg.Name" for a function and "pkg.Type.Name"
// for a method, e.g. "github.com/shop/order.Service.Pay".
func FuncID(fn loader.Func) string {
	return fn.Owner() + "." + fn.Name
}
