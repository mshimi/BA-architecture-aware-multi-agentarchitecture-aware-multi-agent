package testsupport

// GoShop is a small Go backend: two modules with internal/ folders, an
// HTTP handler, a cycle, an access to another module's internals and a
// test.
var GoShop = map[string]string{
	"go.mod": "module example.com/shop\n\ngo 1.22\n",
	"main.go": `package main

import (
	"net/http"

	"example.com/shop/orders"
)

func main() {
	mux := http.NewServeMux()
	mux.HandleFunc("POST /orders", orders.Place)
	mux.HandleFunc("GET /orders/{id}", orders.Find)
	http.ListenAndServe(":8080", mux)
}
`,
	"orders/orders.go": `package orders

import (
	"net/http"

	"example.com/shop/orders/internal/store"
	"example.com/shop/payments"
)

func Place(w http.ResponseWriter, r *http.Request) {
	payments.Charge(r.FormValue("item"))
	store.Save(r.FormValue("item"))
}

func Find(w http.ResponseWriter, r *http.Request) {
	w.Write([]byte(r.PathValue("id")))
}
`,
	"orders/internal/store/store.go": "package store\n\nfunc Save(item string) {}\n",
	"orders/orders_test.go": `package orders

import (
	"net/http/httptest"
	"testing"
)

func TestPlace(t *testing.T) {
	Place(httptest.NewRecorder(), httptest.NewRequest("POST", "/orders", nil))
}
`,
	"payments/payments.go": `package payments

import (
	"example.com/shop/orders"
	"example.com/shop/orders/internal/store"
)

var _ = orders.Find

func Charge(item string) { store.Save(item) }
`,
	"payments/internal/bank/bank.go": "package bank\n\ntype Gateway struct{}\n",
}
