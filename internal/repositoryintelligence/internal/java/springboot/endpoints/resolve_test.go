package endpoints

import (
	"os"
	"path/filepath"
	"reflect"
	"testing"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/properties"
)

func TestResolveEndpoints(t *testing.T) {
	dir := t.TempDir()
	resources := filepath.Join(dir, "src", "main", "resources")
	if err := os.MkdirAll(resources, 0o755); err != nil {
		t.Fatal(err)
	}
	if err := os.WriteFile(filepath.Join(resources, "application.properties"), []byte("app.base-path=${GYG_BASE_PATH:}\n"), 0o644); err != nil {
		t.Fatal(err)
	}
	properties := properties.Read(build.Project{Root: dir, SourceRoots: []string{"src/main/java"}})
	endpoints := []Endpoint{
		{HTTPMethod: "POST", Path: "/${app.base-path:}/1/book", Controller: "gyg.BookingController", Handler: "book"},
		{HTTPMethod: "POST", Path: "/${app.test.base-path:${app.base-path:}}/1/book", Controller: "gyg.BookingController", Handler: "book"},
		{HTTPMethod: "GET", Path: "/api/orders", Controller: "shop.OrderController", Handler: "list"},
	}
	got := Resolve(endpoints, properties)
	want := []Endpoint{
		// both mappings serve /1/book in production: listed once
		{HTTPMethod: "POST", Path: "/1/book", Controller: "gyg.BookingController", Handler: "book", Pattern: "/${app.base-path:}/1/book"},
		{HTTPMethod: "GET", Path: "/api/orders", Controller: "shop.OrderController", Handler: "list"},
	}
	if !reflect.DeepEqual(got, want) {
		t.Errorf("endpoints =\n%+v\nwant\n%+v", got, want)
	}

	// A test that sets the placeholder itself (addPlaceholderValue) reaches it.
	if !Matches(got[0], "POST", "/gygtest/1/book") || !Matches(got[0], "POST", "/1/book") {
		t.Error("the placeholder segment should match a test value and the production value")
	}
	if Matches(got[0], "POST", "/gygtest/1/cancel") {
		t.Error("only the placeholder is open, not the rest of the path")
	}
}
