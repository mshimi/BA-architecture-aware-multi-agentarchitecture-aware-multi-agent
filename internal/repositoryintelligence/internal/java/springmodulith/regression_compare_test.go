package springmodulith

import "testing"

func TestCompareJSONPortable(t *testing.T) {
	golden := []byte(`{
		"Root": "C:\\original\\project",
		"Sources": [{"Parameters": "String first,\r\n    int second", "Arguments": "one\r\ntwo"}]
	}`)
	current := map[string]any{
		"Root": "/checkout/test-projects/example",
		"Sources": []any{map[string]any{
			"Parameters": "String first,\n    int second",
			"Arguments":  "one\ntwo",
		}},
	}
	if differences := compareJSON(t, golden, current); len(differences) != 0 {
		t.Fatalf("location and CRLF/LF differences must not fail: %v", differences)
	}
}

func TestCompareJSONStillDetectsChanges(t *testing.T) {
	cases := []struct {
		name   string
		golden string
		now    any
	}{
		{"text-block whitespace", `{"Arguments":"\"\"\"\n \n\"\"\""}`, map[string]any{"Arguments": "\"\"\"\n  \n\"\"\""}},
		{"parameter type", `{"Parameters":"String value\r\n"}`, map[string]any{"Parameters": "Long value\n"}},
		{"missing newline", `{"Arguments":"one\r\ntwo"}`, map[string]any{"Arguments": "onetwo"}},
		{"spacing", `{"Parameters":"String value"}`, map[string]any{"Parameters": "String  value"}},
		{"escaped characters", `{"Arguments":"one\\r\\ntwo"}`, map[string]any{"Arguments": "one\\ntwo"}},
		{"source path", `{"Path":"src/A.java"}`, map[string]any{"Path": "src/B.java"}},
		{"nested root", `{"Module":{"Root":"first"}}`, map[string]any{"Module": map[string]any{"Root": "second"}}},
		{"module count", `{"Modules":31}`, map[string]any{"Modules": 30}},
		{"list order", `["a","b"]`, []string{"b", "a"}},
		{"missing field", `{"Package":"catalog"}`, map[string]any{}},
	}
	for _, test := range cases {
		if differences := compareJSON(t, []byte(test.golden), test.now); len(differences) == 0 {
			t.Errorf("%s: real difference was hidden", test.name)
		}
	}
}

func TestCompareJSONMaskedCommentPadding(t *testing.T) {
	golden := []byte(`{"Arguments":"name = cart,\r\n          \n @Index(name = owner)"}`)
	now := map[string]any{"Arguments": "name = cart,\n         \n @Index(name = owner)"}
	if differences := compareJSON(t, golden, now); len(differences) != 0 {
		t.Fatalf("CR padding on a masked comment line must not fail: %v", differences)
	}
}
