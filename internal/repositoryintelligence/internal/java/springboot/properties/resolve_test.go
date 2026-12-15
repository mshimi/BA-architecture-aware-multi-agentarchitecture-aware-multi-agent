package properties

import (
	"testing"
)

func TestResolvePlaceholders(t *testing.T) {
	properties := Properties{files: []propertyFile{
		{text: "app.base-path=${GYG_BASE_PATH:}\napp.test.base-path=${GYG_TEST:${app.base-path}}\napi.prefix=/api\n"},
		{text: "server:\n  public:\n    path: /public\n", yaml: true},
	}}
	cases := map[string]string{
		"${api.prefix}/orders":                       "/api/orders",
		"${server.public.path}/x":                    "/public/x", // from the YAML file
		"/${app.base-path}/1/book":                   "//1/book",  // environment variable with an empty default
		"/${app.test.base-path:${app.base-path:}}/1": "//1",       // nested default
		"${missing:/fallback}/y":                     "/fallback/y",
		"${missing}/z":                               "{}/z", // no value, no default
	}
	for text, want := range cases {
		if got := properties.Resolve(text); got != want {
			t.Errorf("Resolve(%q) = %q, want %q", text, got, want)
		}
	}
}
