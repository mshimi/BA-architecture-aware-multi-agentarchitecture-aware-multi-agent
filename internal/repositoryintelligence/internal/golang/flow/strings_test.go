package flow

import (
	"go/ast"
	"reflect"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/golang/gomod"
	"multi_agent/internal/repositoryintelligence/internal/golang/loader"
)

var stringsProject = map[string]string{
	"go.mod": "module example.com/api\n\ngo 1.22\n",
	"api.go": `package api

import (
	"fmt"
	"net/http"
	"path"
)

const Base = "/api"
const Version = Base + "/v1"

func usersPath() string { return Version + "/users" }

func request(method, url string) {}

func Calls(id string) {
	request(http.MethodPost, Version+"/orders")
	request(http.MethodGet, "/orders/"+id)
	request("GET", fmt.Sprintf("%s/orders/%d/items", Base, 42))
	request("GET", usersPath())
	request("DELETE", path.Join(Base, "/carts/"))
}

func Table() {
	tests := []struct {
		method string
		url    string
	}{
		{"GET", "/api/articles"},
		{method: "POST", url: "/api/articles/" + "slug"},
	}
	for _, test := range tests {
		request(test.method, test.url)
	}
}
`,
}

// argumentsOf returns the values of argument i of every call of request.
func argumentsOf(t *testing.T, g *CallGraph, funcID string, argument int) [][]string {
	t.Helper()
	fn, _ := g.Func(funcID)
	var result [][]string
	ast.Inspect(fn.Decl.Body, func(node ast.Node) bool {
		call, ok := node.(*ast.CallExpr)
		if ok {
			if ident, ok := call.Fun.(*ast.Ident); ok && ident.Name == "request" {
				result = append(result, g.Values().StringsOf(fn.Pkg, call.Args[argument]))
			}
		}
		return true
	})
	return result
}

func TestStringsOf(t *testing.T) {
	root := t.TempDir()
	writeFiles(t, root, stringsProject)
	project, _ := gomod.Read(root)
	program, _ := loader.Load(project)
	g := New(program)

	methods := argumentsOf(t, g, "example.com/api.Calls", 0)
	wantMethods := [][]string{{"POST"}, {"GET"}, {"GET"}, {"GET"}, {"DELETE"}}
	if !reflect.DeepEqual(methods, wantMethods) {
		t.Errorf("methods = %v, want %v", methods, wantMethods)
	}

	urls := argumentsOf(t, g, "example.com/api.Calls", 1)
	wantURLs := [][]string{
		{"/api/v1/orders"},       // constants
		{"/orders/{}"},           // a parameter nobody passes a known value to
		{"/api/orders/42/items"}, // fmt.Sprintf
		{"/api/v1/users"},        // a function that returns a string
		{"/api/carts"},           // path.Join
	}
	if !reflect.DeepEqual(urls, wantURLs) {
		t.Errorf("urls = %v, want %v", urls, wantURLs)
	}

	// A table driven test: the fields get every value of the table.
	table := argumentsOf(t, g, "example.com/api.Table", 1)
	if !reflect.DeepEqual(table, [][]string{{"/api/articles", "/api/articles/slug"}}) {
		t.Errorf("table urls = %v", table)
	}
}
