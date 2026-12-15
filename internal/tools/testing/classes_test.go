package testing

import (
	"reflect"
	"testing"
)

func TestClassesOfARun(t *testing.T) {
	outcomes := []testOutcome{
		{class: "com.shop.catalog.BenchmarkC2Tests", status: "failed"},
		{class: "com.shop.ModularityTests", status: "error"},
		{class: "com.shop.catalog.BenchmarkC2Tests", status: "failed"},
		{class: "com.shop.catalog.ProductTests", status: "passed"},
		{class: "com.shop.catalog.ProductTests", status: "skipped"},
		{class: "shop/order", status: "passed"},
	}
	summary := Summary{Classes: classesOf(outcomes)}
	want := []ClassResult{
		{Class: "com.shop.ModularityTests", Tests: 1, Failed: 1},
		{Class: "com.shop.catalog.BenchmarkC2Tests", Tests: 2, Failed: 2},
		{Class: "com.shop.catalog.ProductTests", Tests: 2, Failed: 0},
		{Class: "shop/order", Tests: 1, Failed: 0},
	}
	if !reflect.DeepEqual(summary.Classes, want) {
		t.Errorf("classes = %+v", summary.Classes)
	}
	if got := summary.FailedClasses(); !reflect.DeepEqual(got, []string{"ModularityTests", "BenchmarkC2Tests"}) {
		t.Errorf("failed classes = %v", got)
	}
	if got := summary.Class("ModularityTests"); got.Tests != 1 || got.Failed != 1 {
		t.Errorf("by simple name: %+v", got)
	}
	if got := summary.Class("com.shop.catalog.ProductTests"); got.Tests != 2 || got.Failed != 0 {
		t.Errorf("by full name: %+v", got)
	}
	if got := summary.Class("order"); got.Tests != 1 {
		t.Errorf("a Go package by its last part: %+v", got)
	}
	if got := summary.Class("ArchitectureTests"); got.Tests != 0 {
		t.Errorf("a class that did not run: %+v", got)
	}
}
