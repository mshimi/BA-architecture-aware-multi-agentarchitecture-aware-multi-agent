package testlinks

import (
	"fmt"
	"reflect"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/endpoints"
	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/fixtures"
)

var testedProject = map[string]string{
	"go.mod": "module example.com/shop\n\ngo 1.22\n",
	"web/web.go": `package web

import (
	"github.com/gin-gonic/gin"

	"example.com/shop/order"
)

type Handler struct {
	Service *order.Service
}

func Register(r *gin.RouterGroup, h *Handler) {
	r.POST("/:id/pay", h.Pay)
}

func (h *Handler) Pay(c *gin.Context) {
	h.Service.Pay(c.Param("id"))
}
`,
	"order/order.go": `package order

type Repository interface {
	MarkPaid(id string) error
}

type Service struct {
	Repo Repository
}

func (s *Service) Pay(id string) {
	s.Repo.MarkPaid(id)
}

func (s *Service) Cancel(id string) {}
`,
	"order/postgres.go": `package order

type Postgres struct{}

func (p *Postgres) MarkPaid(id string) error { return nil }
`,
	"order/order_test.go": `package order

import "testing"

type fakeRepository struct{}

func (fakeRepository) MarkPaid(id string) error { return nil }

func TestPayWithFake(t *testing.T) {
	s := &Service{Repo: fakeRepository{}}
	s.Pay("1")
}

func TestPayWithDatabase(t *testing.T) {
	s := &Service{Repo: &Postgres{}}
	s.Pay("1")
}

func TestCancelWithHelper(t *testing.T) {
	cancelFirst(&Service{})
}

func cancelFirst(s *Service) { s.Cancel("1") }

func BenchmarkPay(b *testing.B) {}
`,
	"web/web_test.go": `package web

import (
	"net/http"
	"net/http/httptest"
	"testing"

	"github.com/gin-gonic/gin"

	"example.com/shop/order"
)

const base = "/orders"

func newRouter() *gin.Engine {
	r := gin.New()
	Register(r.Group(base), &Handler{Service: &order.Service{Repo: &order.Postgres{}}})
	return r
}

func TestPayOverHTTP(t *testing.T) {
	tests := []struct {
		method string
		url    string
	}{
		{http.MethodPost, base + "/42/pay"},
		{"GET", base + "/42/pay"}, // no such route
	}
	for _, test := range tests {
		req := httptest.NewRequest(test.method, test.url, nil)
		newRouter().ServeHTTP(httptest.NewRecorder(), req)
	}
}

func TestSomethingElse(t *testing.T) {
	_ = httptest.NewRequest("GET", "/unknown", nil)
}
`,
	"main.go": `package main

import (
	"github.com/gin-gonic/gin"

	"example.com/shop/order"
	"example.com/shop/web"
)

func main() {
	r := gin.New()
	web.Register(r.Group("/orders"), &web.Handler{Service: &order.Service{Repo: &order.Postgres{}}})
}
`,
}

// linkLines prints the tests of a function as "TestName level via".
func linkLines(links []Link) []string {
	var lines []string
	for _, link := range links {
		lines = append(lines, fmt.Sprintf("%s %d %s", link.Test.Name, link.Level, link.Via))
	}
	return lines
}

func shopTestIndex(t *testing.T, maxLevel int) *Index {
	g := fixtures.LoadGraph(t, testedProject)
	return New(g, endpoints.Find(g), maxLevel)
}

func TestFindsTestFunctions(t *testing.T) {
	index := shopTestIndex(t, 5)
	var names []string
	for _, test := range index.Tests() {
		names = append(names, test.Name)
	}
	want := []string{"TestCancelWithHelper", "TestPayWithDatabase", "TestPayWithFake", "TestPayOverHTTP", "TestSomethingElse"}
	if !reflect.DeepEqual(names, want) {
		t.Errorf("tests = %v, want %v (no benchmarks, no helpers)", names, want)
	}
}

func TestTestsPerFunction(t *testing.T) {
	index := shopTestIndex(t, 5)
	cases := map[string][]string{
		// called directly by two tests; reached over HTTP one level deeper
		"example.com/shop/order.Service.Pay": {
			"TestPayWithDatabase 1 call",
			"TestPayWithFake 1 call",
			"TestPayOverHTTP 2 endpoint",
		},
		// the handler: only the POST request reaches it
		"example.com/shop/web.Handler.Pay": {"TestPayOverHTTP 1 endpoint"},
		// TestPayWithFake replaces the repository with a fake: the real
		// one is not tested by it
		"example.com/shop/order.Postgres.MarkPaid": {
			"TestPayWithDatabase 2 call",
			"TestPayOverHTTP 3 endpoint",
		},
		// a helper in the test file is not a level of its own
		"example.com/shop/order.Service.Cancel": {"TestCancelWithHelper 1 call"},
	}
	for id, want := range cases {
		if got := linkLines(index.TestsFor(id)); !reflect.DeepEqual(got, want) {
			t.Errorf("%s:\n%v\nwant\n%v", id, strings.Join(got, "\n"), strings.Join(want, "\n"))
		}
	}
}

func TestTestLevelLimit(t *testing.T) {
	index := shopTestIndex(t, 1)
	if got := linkLines(index.TestsFor("example.com/shop/order.Postgres.MarkPaid")); len(got) != 0 {
		t.Errorf("level 2 and 3 are beyond the limit of 1: %v", got)
	}
}

var rpcTestProject = map[string]string{
	"go.mod": fixtures.RPCProject["go.mod"],
	"api/bank_grpc.pb.go": fixtures.RPCProject["api/bank_grpc.pb.go"] + `
type BankClient struct{ cc grpc.ClientConnInterface }

func (c *BankClient) Deposit(ctx context.Context, in *DepositRequest) (*DepositResponse, error) {
	out := new(DepositResponse)
	err := c.cc.Invoke(ctx, "/bank.v1.Bank/Deposit", in, out)
	return out, err
}
`,
	"server/server.go": fixtures.RPCProject["server/server.go"],
	"server/server_test.go": `package server

import (
	"context"
	"net/rpc"
	"testing"

	"example.com/bank/api"
)

func TestDepositOverGRPC(t *testing.T) {
	client := &api.BankClient{}
	client.Deposit(context.Background(), &api.DepositRequest{})
}

func TestBalanceOverJSONRPC(t *testing.T) {
	client, _ := rpc.Dial("tcp", "localhost:1234")
	var reply int
	client.Call("Ledger.Balance", Args{}, &reply)
}
`,
}

func TestTestsThroughGRPCAndJSONRPC(t *testing.T) {
	g := fixtures.LoadGraph(t, rpcTestProject)
	index := New(g, endpoints.Find(g), 5)

	// The generated client is passed through: the server method is level 1.
	if got := linkLines(index.TestsFor("example.com/bank/server.server.Deposit")); !reflect.DeepEqual(got, []string{"TestDepositOverGRPC 1 endpoint"}) {
		t.Errorf("Deposit tests = %v", got)
	}
	if got := linkLines(index.TestsFor("example.com/bank/server.Ledger.Balance")); !reflect.DeepEqual(got, []string{"TestBalanceOverJSONRPC 1 endpoint"}) {
		t.Errorf("Balance tests = %v", got)
	}
}

func TestRequestPath(t *testing.T) {
	cases := map[string]string{
		"/api/x":                      "/api/x",
		"http://localhost:8080/api/x": "/api/x",
		"{}/api/x":                    "/api/x",
		"https://example.com":         "/",
	}
	for url, want := range cases {
		if got := requestPath(url); got != want {
			t.Errorf("requestPath(%q) = %q, want %q", url, got, want)
		}
	}
}

var helperProject = map[string]string{
	"go.mod": "module example.com/shop\n\ngo 1.22\n",
	"api/api.go": `package api

import "github.com/labstack/echo/v4"

func Register(e *echo.Echo) {
	e.GET("/health", Health)
	e.POST("/logout", Logout)
}

func Health(c echo.Context) error { return nil }
func Logout(c echo.Context) error { return nil }
`,
	"api/api_test.go": `package api

import (
	"net/http/httptest"
	"testing"

	"github.com/go-resty/resty/v2"
)

type fixture struct{}

func (f *fixture) send(method, path string) {
	_ = httptest.NewRequest(method, path, nil)
}

func (f *fixture) logout() { f.send("POST", "/logout") }

func TestHealth(t *testing.T) {
	f := &fixture{}
	f.send("GET", "/health")
}

func TestLogout(t *testing.T) {
	f := &fixture{}
	f.logout()
}

func TestHealthOverClient(t *testing.T) {
	client := resty.New()
	client.R().Get("http://localhost:8080/health")
}
`,
}

func TestRequestsThroughHelpersKeepTheirArguments(t *testing.T) {
	g := fixtures.LoadGraph(t, helperProject)
	index := New(g, endpoints.Find(g), 5)

	// send(method, path) serves both tests, but each test reaches only the
	// endpoint it sends to.
	if got := linkLines(index.TestsFor("example.com/shop/api.Health")); !reflect.DeepEqual(got, []string{"TestHealth 1 endpoint", "TestHealthOverClient 1 endpoint"}) {
		t.Errorf("Health tests = %v", got)
	}
	if got := linkLines(index.TestsFor("example.com/shop/api.Logout")); !reflect.DeepEqual(got, []string{"TestLogout 1 endpoint"}) {
		t.Errorf("Logout tests = %v", got)
	}
	if got := index.TestsOfEndpoint("POST /logout"); len(got) != 1 || got[0].Name != "TestLogout" {
		t.Errorf("tests of POST /logout = %v", got)
	}
}

var tableHelperProject = map[string]string{
	"go.mod": "module example.com/shop\n\ngo 1.22\n",
	"api/api.go": `package api

import "github.com/labstack/echo/v4"

func Register(e *echo.Echo) {
	e.GET("/albums", Albums)
	e.POST("/login", Login)
}

func Albums(c echo.Context) error { return nil }
func Login(c echo.Context) error  { return nil }
`,
	"testkit/testkit.go": `package testkit

import "net/http/httptest"

type Case struct {
	Method string
	URL    string
}

// Endpoint sends the request of one test case.
func Endpoint(tc Case) {
	_ = httptest.NewRequest(tc.Method, tc.URL, nil)
}
`,
	"api/albums_test.go": `package api

import (
	"testing"

	"example.com/shop/testkit"
)

func TestAlbums(t *testing.T) {
	tests := []testkit.Case{{"GET", "/albums"}}
	for _, tc := range tests {
		testkit.Endpoint(tc)
	}
}
`,
	"api/login_test.go": `package api

import (
	"testing"

	"example.com/shop/testkit"
)

func TestLogin(t *testing.T) {
	testkit.Endpoint(testkit.Case{Method: "POST", URL: "/login"})
}
`,
}

func TestTableRowsThroughASharedHelper(t *testing.T) {
	g := fixtures.LoadGraph(t, tableHelperProject)
	index := New(g, endpoints.Find(g), 5)

	// Both tests use testkit.Endpoint(tc); each reaches only the URL of
	// its own cases.
	if got := linkLines(index.TestsFor("example.com/shop/api.Albums")); !reflect.DeepEqual(got, []string{"TestAlbums 1 endpoint"}) {
		t.Errorf("Albums tests = %v", got)
	}
	if got := linkLines(index.TestsFor("example.com/shop/api.Login")); !reflect.DeepEqual(got, []string{"TestLogin 1 endpoint"}) {
		t.Errorf("Login tests = %v", got)
	}
}
