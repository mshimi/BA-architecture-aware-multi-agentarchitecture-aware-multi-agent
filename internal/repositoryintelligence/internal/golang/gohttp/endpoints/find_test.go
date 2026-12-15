package endpoints

import (
	"reflect"
	"strings"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/golang/gohttp/fixtures"
)

// endpointLines lists endpoints as "METHOD path handler", without the
// module path.
func endpointLines(endpoints []Endpoint, module string) []string {
	var lines []string
	for _, e := range endpoints {
		lines = append(lines, e.HTTPMethod+" "+e.Path+" "+strings.TrimPrefix(e.Handler, module+"/"))
	}
	return lines
}

var routerProject = map[string]string{
	"go.mod": "module example.com/shop\n\ngo 1.22\n",
	"main.go": `package main

import (
	"net/http"

	"github.com/gin-gonic/gin"

	"example.com/shop/orders"
)

func main() {
	r := gin.New()
	api := r.Group("/api")
	orders.Register(api.Group("/orders"))
	r.GET("/ping", func(c *gin.Context) {})

	mux := http.NewServeMux()
	mux.HandleFunc("POST /hooks/{name}", orders.Hook)
	http.Post("http://example.com/x", "application/json", nil) // a client call, not a route
}
`,
	"orders/orders.go": `package orders

import (
	"net/http"

	"github.com/gin-gonic/gin"
)

const byID = "/:id"

func Register(router *gin.RouterGroup) {
	router.GET("", List)
	router.POST(byID+"/pay", auth(), Pay) // gin: the handler comes last
}

func auth() gin.HandlerFunc { return nil }

func List(c *gin.Context) {}
func Pay(c *gin.Context)  {}

func Hook(w http.ResponseWriter, r *http.Request) {}
`,
	"orders/orders_test.go": `package orders

import "github.com/gin-gonic/gin"

func setup() {
	r := gin.New()
	Register(r.Group("/test-only")) // test routers are not part of the API
	r.GET("/test-route", List)
}
`,
}

func TestFindRoutesGinAndNetHTTP(t *testing.T) {
	g := fixtures.LoadGraph(t, routerProject)
	got := endpointLines(Find(g), "example.com/shop")
	want := []string{
		"GET /api/orders orders.List",
		"POST /api/orders/:id/pay orders.Pay",
		"POST /hooks/{name} orders.Hook",
		"GET /ping example.com/shop.main.func1",
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("endpoints =\n%v\nwant\n%v", strings.Join(got, "\n"), strings.Join(want, "\n"))
	}
}

var chiProject = map[string]string{
	"go.mod": "module example.com/shop\n\ngo 1.22\n",
	"server.go": `package shop

import (
	"net/http"

	"github.com/go-chi/chi/v5"
	"github.com/gorilla/mux"
)

type Handler struct{}

func (h *Handler) List(w http.ResponseWriter, r *http.Request)   {}
func (h *Handler) Create(w http.ResponseWriter, r *http.Request) {}
func (h *Handler) Stats(w http.ResponseWriter, r *http.Request)  {}

func Routes(h *Handler) http.Handler {
	r := chi.NewRouter()
	r.Route("/api/items", func(r chi.Router) {
		r.Get("/", h.List)
		r.Post("/", h.Create)
	})
	r.Mount("/admin", adminRouter(h))
	return r
}

func adminRouter(h *Handler) http.Handler {
	r := chi.NewRouter()
	r.Get("/stats", h.Stats)
	return r
}

func Gorilla(h *Handler) {
	r := mux.NewRouter()
	api := r.PathPrefix("/v2").Subrouter()
	api.HandleFunc("/items", h.Create).Methods("POST", "PUT")
}
`,
}

func TestFindRoutesChiAndGorilla(t *testing.T) {
	g := fixtures.LoadGraph(t, chiProject)
	got := endpointLines(Find(g), "example.com/shop")
	want := []string{
		"GET /admin/stats example.com/shop.Handler.Stats",
		"GET /api/items/ example.com/shop.Handler.List",
		"POST /api/items/ example.com/shop.Handler.Create",
		"POST /v2/items example.com/shop.Handler.Create",
		"PUT /v2/items example.com/shop.Handler.Create",
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("endpoints =\n%v\nwant\n%v", strings.Join(got, "\n"), strings.Join(want, "\n"))
	}
}

func TestFindGRPCGatewayAndJSONRPC(t *testing.T) {
	g := fixtures.LoadGraph(t, fixtures.RPCProject)
	got := endpointLines(Find(g), "example.com/bank")
	want := []string{
		"GRPC /bank.v1.Bank/Deposit server.server.Deposit",
		"POST /v1/accounts/{account_id}/deposit server.server.Deposit",
		"JSONRPC Ledger.Balance server.Ledger.Balance",
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("endpoints =\n%v\nwant\n%v", strings.Join(got, "\n"), strings.Join(want, "\n"))
	}
}

func TestSplitPatternAndJoinPath(t *testing.T) {
	if method, path := splitPattern("ANY", "GET /items/{id}"); method != "GET" || path != "/items/{id}" {
		t.Errorf("splitPattern = %s %s", method, path)
	}
	if method, path := splitPattern("ANY", "example.com/static/"); method != "ANY" || path != "/static/" {
		t.Errorf("splitPattern with host = %s %s", method, path)
	}
	cases := map[[2]string]string{
		{"/api", "/users"}:  "/api/users",
		{"/api/", "users/"}: "/api/users/",
		{"", ""}:            "/",
		{"/api", ""}:        "/api",
	}
	for parts, want := range cases {
		if got := joinPath(parts[0], parts[1]); got != want {
			t.Errorf("joinPath(%q, %q) = %q, want %q", parts[0], parts[1], got, want)
		}
	}
}
