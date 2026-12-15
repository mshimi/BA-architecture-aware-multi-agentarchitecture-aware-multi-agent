package syntax

import (
	"reflect"
	"testing"
)

func TestAnnotationValues(t *testing.T) {
	cases := []struct {
		raw  string
		want map[string][]string
	}{
		{`type = Type.OPEN`, map[string][]string{"type": {"Type.OPEN"}}},
		{`allowedDependencies = {"shared", "order::api"}`, map[string][]string{"allowedDependencies": {"shared", "order::api"}}},
		{`allowedDependencies = "shared"`, map[string][]string{"allowedDependencies": {"shared"}}},
		{`allowedDependencies = {}`, map[string][]string{"allowedDependencies": {}}},
		{`"api"`, map[string][]string{"value": {"api"}}},
		{`displayName = "a = b, c"`, map[string][]string{"displayName": {"a = b, c"}}},
		{``, map[string][]string{}},
	}
	for _, c := range cases {
		got := Annotation{Arguments: c.raw}.Values()
		if !reflect.DeepEqual(got, c.want) {
			t.Errorf("Values of %q = %v, want %v", c.raw, got, c.want)
		}
	}
}
