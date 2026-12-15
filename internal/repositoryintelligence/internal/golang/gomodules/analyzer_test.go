package gomodules

import (
	"context"
	"os"
	"path/filepath"
	"reflect"
	"testing"
)

func writeFiles(t *testing.T, root string, files map[string]string) {
	t.Helper()
	for name, content := range files {
		path := filepath.Join(root, filepath.FromSlash(name))
		if err := os.MkdirAll(filepath.Dir(path), 0o755); err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(path, []byte(content), 0o644); err != nil {
			t.Fatal(err)
		}
	}
}

// shop has three modules (orders, payments, shipping) and shared code in
// the module root's internal/ and in pkg/.
var shop = map[string]string{
	"go.mod":                    "module example.com/shop\n\ngo 1.22\n",
	"internal/config/config.go": "package config\n\ntype Config struct{}\n",
	"pkg/money/money.go":        "package money\n\ntype Amount int\n",
	"orders/orders.go": `package orders

import (
	"example.com/shop/internal/config"
	"example.com/shop/payments"
)

type Service struct {
	cfg      config.Config
	payments *payments.Client
}
`,
	"orders/internal/store/store.go": "package store\n\ntype Store struct{}\n",
	"payments/payments.go": `package payments

import "example.com/shop/orders"

type Client struct{}

var _ orders.Service
`,
	"payments/internal/bank/bank.go": "package bank\n\ntype bank struct{}\n\ntype Gateway struct{}\n",
	"shipping/shipping.go": `package shipping

import (
	"example.com/shop/payments/internal/bank"
	"example.com/shop/pkg/money"
)

var _ bank.Gateway
var _ money.Amount
`,
	"shipping/internal/route/route.go": "package route\n",
	"shipping/shipping_test.go": `package shipping

import "example.com/shop/orders"

var _ orders.Service // tests do not count
`,
}

func analyzeShop(t *testing.T) knowledge {
	t.Helper()
	root := t.TempDir()
	writeFiles(t, root, shop)
	result, err := analyze(context.Background(), root)
	if err != nil {
		t.Fatal(err)
	}
	return result
}

func TestModules(t *testing.T) {
	result := analyzeShop(t)

	var names []string
	for _, module := range result.modules {
		names = append(names, module.Name)
	}
	if !reflect.DeepEqual(names, []string{"orders", "payments", "shipping"}) {
		t.Fatalf("modules = %v", names)
	}

	orders := result.modules[0]
	if orders.BasePackage != "example.com/shop/orders" || !reflect.DeepEqual(orders.Packages, []string{"example.com/shop/orders", "example.com/shop/orders/internal/store"}) {
		t.Errorf("orders = %+v", orders)
	}
	// Exported types outside internal/ only.
	if !reflect.DeepEqual(orders.ExposedTypes, []string{"example.com/shop/orders.Service"}) {
		t.Errorf("exposed types of orders = %v", orders.ExposedTypes)
	}
}

func TestDependencies(t *testing.T) {
	result := analyzeShop(t)
	got := map[string][]string{}
	for _, module := range result.modules {
		for _, dependency := range module.Dependencies {
			got[module.Name] = append(got[module.Name], dependency.Target)
		}
	}
	// Shared code (internal/config, pkg/money) is no module; imports in
	// tests do not count.
	want := map[string][]string{
		"orders":   {"payments"},
		"payments": {"orders"},
		"shipping": {"payments"},
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("dependencies = %v, want %v", got, want)
	}

	reference := result.modules[0].Dependencies[0].References[0]
	if reference.File != "orders/orders.go" || reference.Line != 5 || reference.Package != "example.com/shop/payments" {
		t.Errorf("reference = %+v", reference)
	}
}

func TestViolations(t *testing.T) {
	result := analyzeShop(t)
	var got []string
	for _, violation := range result.violations {
		got = append(got, violation.Kind+": "+violation.Description)
	}
	want := []string{
		"cycle: cycle between modules orders, payments, e.g. orders -> payments -> orders",
		"internal_access: module shipping imports example.com/shop/payments/internal/bank, which is internal to module payments",
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("violations =\n%v\nwant\n%v", got, want)
	}
}

func TestSupportsNeedsModules(t *testing.T) {
	root := t.TempDir()
	writeFiles(t, root, map[string]string{
		"go.mod":                    "module example.com/app\n",
		"internal/config/config.go": "package config\n", // the root's internal/ makes no module
		"users/users.go":            "package users\n",
	})
	if ok, err := New().Supports(context.Background(), root); ok || err != nil {
		t.Errorf("Supports = %v, %v; want false: no folder below the root has internal/", ok, err)
	}
	if ok, _ := New().Supports(context.Background(), t.TempDir()); ok {
		t.Error("a folder without go.mod is no Go project")
	}
}
