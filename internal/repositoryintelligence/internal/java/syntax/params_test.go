package syntax

import (
	"slices"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/lexical"
)

func TestParams(t *testing.T) {
	method := Method{Parameters: `@RequestBody @Valid CreateOrder command, final List<Line> lines,
            @PathVariable("id") UUID id, Map<String, Integer> counts, String... tags`}

	want := []Param{
		{Name: "command", Type: "CreateOrder"},
		{Name: "lines", Type: "List<Line>"},
		{Name: "id", Type: "UUID"},
		{Name: "counts", Type: "Map<String, Integer>"},
		{Name: "tags", Type: "String..."},
	}
	if got := method.Params(); !slices.Equal(got, want) {
		t.Errorf("params = %+v\nwant     %+v", got, want)
	}
	if got := (Method{}).Params(); len(got) != 0 {
		t.Errorf("no parameters: %+v", got)
	}
}

func TestBaseTypeName(t *testing.T) {
	cases := map[string]string{
		"Order":                "Order",
		"List<Order>":          "List",
		"Order[]":              "Order",
		"String...":            "String",
		"Map<String, Order>":   "Map",
		"com.shop.order.Order": "com.shop.order.Order",
	}
	for input, want := range cases {
		if got := lexical.BaseTypeName(input); got != want {
			t.Errorf("baseTypeName(%q) = %q, want %q", input, got, want)
		}
	}
}
