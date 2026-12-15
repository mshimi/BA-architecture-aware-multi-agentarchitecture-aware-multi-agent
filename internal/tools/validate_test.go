package tools

import (
	"encoding/json"
	"strings"
	"testing"
)

func TestValidateNamesAllProblemsAndMarkup(t *testing.T) {
	schema := Object(map[string]Schema{
		"status":  Enum("How it went.", "done", "blocked"),
		"summary": String("What was done."),
		"files":   Array("The files.", String("A file.")),
	}, "status", "summary", "files")

	got := Validate(schema, json.RawMessage(`{"status":"finished","extra":1}`))
	want := "summary is required; files is required; extra is not allowed; allowed are: files, status, summary; status must be one of: done, blocked"
	if got != want {
		t.Errorf("got  %q\nwant %q", got, want)
	}

	got = Validate(schema, json.RawMessage(`{"status":"done","summary":"<parameter name=\"files\">a.go</parameter>"}`))
	if !strings.HasPrefix(got, "Your call was written as text: summary holds tool-call markup") || !strings.HasSuffix(got, "Also: files is required") {
		t.Errorf("markup: %q", got)
	}

	// Markup in a valid result is no problem: the text may quote it.
	if got := Validate(schema, json.RawMessage(`{"status":"done","summary":"wrote <item>","files":[]}`)); got != "" {
		t.Errorf("a valid result with markup in a text must pass: %q", got)
	}
}

func TestValidate(t *testing.T) {
	schema := Object(map[string]Schema{
		"status":  Enum("How it went.", "done", "blocked"),
		"summary": String("What was done."),
		"files":   Array("The files.", String("A file.")),
		"count":   Integer("How many.", 1),
		"draft":   Boolean("A draft."),
		"scope":   Object(map[string]Schema{"module": String("A module.")}),
	}, "status", "summary")

	tests := []struct {
		data string
		want string // part of the message; empty when valid
	}{
		{`{"status":"done","summary":"ok"}`, ""},
		{`{"status":"done","summary":"ok","files":["a.go"],"count":2,"draft":false,"scope":{"module":"order"}}`, ""},
		{`{"summary":"ok"}`, "status is required"},
		{`{"status":"finished","summary":"ok"}`, "status must be one of: done, blocked"},
		{`{"status":"done","summary":3}`, "summary must be a string"},
		{`{"status":"done","summary":"ok","files":"a.go"}`, "files must be a list"},
		{`{"status":"done","summary":"ok","files":["a.go",7]}`, "files[1] must be a string"},
		{`{"status":"done","summary":"ok","count":0}`, "count must be at least 1"},
		{`{"status":"done","summary":"ok","count":1.5}`, "count must be a whole number"},
		{`{"status":"done","summary":"ok","draft":"yes"}`, "draft must be true or false"},
		{`{"status":"done","summary":"ok","scope":{"modul":"x"}}`, "scope.modul is not allowed; allowed are: module"},
		{`{"status":"done","summary":"ok","extra":1}`, "extra is not allowed"},
		{`["done"]`, "the value must be an object"},
		{`{"status":`, "not valid JSON"},
	}
	for _, test := range tests {
		got := Validate(schema, json.RawMessage(test.data))
		switch {
		case test.want == "" && got != "":
			t.Errorf("%s should be valid: %s", test.data, got)
		case test.want != "" && !strings.Contains(got, test.want):
			t.Errorf("%s: want %q, got %q", test.data, test.want, got)
		}
	}
}

// TestRecoverMarkup: the shape claude-haiku-5-5 produced on 2026-10-10 (the
// next parameter leaked into the interpretation string), and the pilot's
// <item> list shape.
func TestRecoverMarkup(t *testing.T) {
	leaked := json.RawMessage(`{"interpretation": "Move the endpoint.</interpretation>\n<parameter name=\"modules\">[\"customer\", \"security\"]",` +
		` "files": ["a/B.java"], "tests": ["BTest"], "tasks": []}`)
	repaired, changed := RecoverMarkup(leaked)
	if !changed {
		t.Fatal("the leaked parameter must be recovered")
	}
	var object map[string]any
	if err := json.Unmarshal(repaired, &object); err != nil {
		t.Fatal(err)
	}
	if object["interpretation"] != "Move the endpoint." {
		t.Errorf("interpretation = %q", object["interpretation"])
	}
	if modules, _ := object["modules"].([]any); len(modules) != 2 || modules[0] != "customer" {
		t.Errorf("modules = %v", object["modules"])
	}
	if files, _ := object["files"].([]any); len(files) != 1 {
		t.Errorf("the other arguments must stay: %v", object["files"])
	}

	items := json.RawMessage(`{"modules": "<item>catalog</item><item>orders</item></invoke><parameter name=\"files\"><item>x/A.java</item>", "tasks": []}`)
	repaired, changed = RecoverMarkup(items)
	object = nil
	json.Unmarshal(repaired, &object)
	if modules, _ := object["modules"].([]any); !changed || len(modules) != 2 || modules[1] != "orders" {
		t.Errorf("the string's own <item>s become its list: %v", object["modules"])
	}
	if files, _ := object["files"].([]any); len(files) != 1 || files[0] != "x/A.java" {
		t.Errorf("files from <item>s = %v", object["files"])
	}

	if _, changed := RecoverMarkup(json.RawMessage(`{"interpretation":"plain","modules":["a"]}`)); changed {
		t.Error("a clean call must not change")
	}
}
