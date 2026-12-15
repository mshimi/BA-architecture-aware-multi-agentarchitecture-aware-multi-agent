package dependencies

import (
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/syntax"
)

func TestImportedType(t *testing.T) {
	cases := map[syntax.Import]string{
		{Name: "com.shop.Order"}:                                 "com.shop.Order",
		{Name: "com.shop.Order.create", Static: true}:            "com.shop.Order",
		{Name: "com.shop.*", Wildcard: true}:                     "com.shop.*",
		{Name: "com.shop.Order.*", Static: true, Wildcard: true}: "com.shop.Order",
	}
	for imported, want := range cases {
		if got := importedType(imported); got != want {
			t.Errorf("importedType(%+v) = %q, want %q", imported, got, want)
		}
	}
}
