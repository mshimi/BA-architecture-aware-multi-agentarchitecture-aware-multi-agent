package tools

import (
	"bytes"
	"encoding/json"
	"fmt"
	"math"
	"slices"
	"sort"
	"strings"
)

// Validate checks JSON data against a schema: types, required properties,
// no unknown properties in closed objects, enum values, list items and
// minimums. It returns what is wrong, for the model to correct it, or ""
// when the data fits. It covers the parts of JSON Schema that Schema has.
// All problems of an object are named at once, so one correction can fix
// them all.
func Validate(schema Schema, data json.RawMessage) string {
	decoder := json.NewDecoder(bytes.NewReader(data))
	decoder.UseNumber()
	var value any
	if err := decoder.Decode(&value); err != nil {
		return "not valid JSON: " + err.Error()
	}
	problem := validateValue(schema, value, "")
	if markup := markupProblem(value); markup != "" && problem != "" {
		return markup + " Also: " + problem
	}
	return problem
}

// toolCallMarkup are pieces of a tool call written as text. A model
// sometimes writes the rest of its call into one argument, e.g.
// "modules": "<item>catalog</item></invoke><parameter name=\"files\">...";
// the arguments after it are then lost.
var toolCallMarkup = []string{"<parameter", "<item>", "</invoke>", "<invoke"}

// markupProblem names the arguments that hold tool-call markup, or "".
// Only the top level is checked: that is where the pilot runs broke.
func markupProblem(value any) string {
	object, ok := value.(map[string]any)
	if !ok {
		return ""
	}
	var names []string
	for name, field := range object {
		text, ok := field.(string)
		if ok && hasMarkup(text) {
			names = append(names, name)
		}
	}
	if len(names) == 0 {
		return ""
	}
	sort.Strings(names)
	return fmt.Sprintf("Your call was written as text: %s holds tool-call markup (%s), so the arguments after it were lost. "+
		"Send every argument as JSON, lists as lists, e.g. \"modules\": [\"catalog\", \"orders\"].",
		strings.Join(names, " and "), strings.Join(toolCallMarkup, ", "))
}

// RecoverMarkup repairs a call whose model wrote part of it as text: a
// string argument ends with "</name>" and the next arguments follow as
// `<parameter name="x">value`, which the JSON then holds inside the string.
// The pieces are cut off and become arguments of their own (JSON values
// where they parse, lists of <item>s, else the text), unless the argument
// exists already; the string itself is read the same way. It returns the repaired data and whether anything changed.
// Seen with claude-haiku-5-5 on 2026-10-10: one run spent 11 finish calls
// and its whole budget on an otherwise complete plan.
func RecoverMarkup(data json.RawMessage) (json.RawMessage, bool) {
	var object map[string]any
	if err := json.Unmarshal(data, &object); err != nil {
		return data, false
	}
	changed := false
	for name, field := range object {
		text, ok := field.(string)
		if !ok || !hasMarkup(text) {
			continue
		}
		cut := len(text)
		for _, marker := range []string{"</" + name + ">", "<parameter", "</invoke>", "<invoke"} {
			if i := strings.Index(text, marker); i >= 0 && i < cut {
				cut = i
			}
		}
		for parameter, value := range leakedParameters(text[cut:]) {
			if _, exists := object[parameter]; !exists {
				object[parameter] = value
			}
		}
		object[name] = leakedValue(strings.TrimSpace(text[:cut]))
		changed = true
	}
	if !changed {
		return data, false
	}
	repaired, err := json.Marshal(object)
	if err != nil {
		return data, false
	}
	return repaired, true
}

// leakedParameters reads `<parameter name="x">value</parameter>` pieces
// from text; the closing tag may be missing at the end.
func leakedParameters(text string) map[string]any {
	parameters := map[string]any{}
	for {
		start := strings.Index(text, "<parameter name=\"")
		if start < 0 {
			return parameters
		}
		rest := text[start+len("<parameter name=\""):]
		quote := strings.Index(rest, "\">")
		if quote < 0 {
			return parameters
		}
		name := rest[:quote]
		rest = rest[quote+2:]
		end := len(rest)
		for _, marker := range []string{"</parameter>", "<parameter", "</invoke>"} {
			if i := strings.Index(rest, marker); i >= 0 && i < end {
				end = i
			}
		}
		parameters[name] = leakedValue(strings.TrimSpace(rest[:end]))
		text = rest[end:]
	}
}

// leakedValue is a leaked parameter's value: JSON where it parses, a list
// of <item>s, else the text itself.
func leakedValue(text string) any {
	var value any
	if json.Unmarshal([]byte(text), &value) == nil {
		return value
	}
	if strings.Contains(text, "<item>") {
		var items []any
		for _, part := range strings.Split(text, "<item>")[1:] {
			item, _, _ := strings.Cut(part, "</item>")
			items = append(items, strings.TrimSpace(item))
		}
		return items
	}
	return text
}

func hasMarkup(text string) bool {
	for _, markup := range toolCallMarkup {
		if strings.Contains(text, markup) {
			return true
		}
	}
	return false
}

// validateValue checks one value; path says where it is, e.g. "tests[2]".
func validateValue(schema Schema, value any, path string) string {
	where := path
	if where == "" {
		where = "the value"
	}
	switch schema.Type {
	case "object":
		object, ok := value.(map[string]any)
		if !ok {
			return where + " must be an object"
		}
		var problems []string
		for _, name := range schema.Required {
			if _, found := object[name]; !found {
				problems = append(problems, fmt.Sprintf("%s is required", join(path, name)))
			}
		}
		var names []string
		for name := range object {
			names = append(names, name)
		}
		sort.Strings(names)
		for _, name := range names {
			property, known := schema.Properties[name]
			if !known {
				if schema.AdditionalProperties != nil && !*schema.AdditionalProperties {
					problems = append(problems, fmt.Sprintf("%s is not allowed; allowed are: %s", join(path, name), strings.Join(propertyNames(schema), ", ")))
				}
				continue
			}
			if message := validateValue(property, object[name], join(path, name)); message != "" {
				problems = append(problems, message)
			}
		}
		return strings.Join(problems, "; ")
	case "array":
		list, ok := value.([]any)
		if !ok {
			return where + " must be a list"
		}
		if schema.Items != nil {
			for i, item := range list {
				if message := validateValue(*schema.Items, item, fmt.Sprintf("%s[%d]", path, i)); message != "" {
					return message
				}
			}
		}
	case "string":
		text, ok := value.(string)
		if !ok {
			return where + " must be a string"
		}
		if len(schema.Enum) > 0 && !slices.Contains(schema.Enum, text) {
			return fmt.Sprintf("%s must be one of: %s", where, strings.Join(schema.Enum, ", "))
		}
	case "integer", "number":
		number, ok := value.(json.Number)
		if !ok {
			return where + " must be a " + numberName[schema.Type]
		}
		float, err := number.Float64()
		if err != nil || (schema.Type == "integer" && float != math.Trunc(float)) {
			return where + " must be a " + numberName[schema.Type]
		}
		if schema.Minimum != nil && float < float64(*schema.Minimum) {
			return fmt.Sprintf("%s must be at least %d", where, *schema.Minimum)
		}
	case "boolean":
		if _, ok := value.(bool); !ok {
			return where + " must be true or false"
		}
	}
	return ""
}

// numberName is how a message names a number type.
var numberName = map[string]string{"integer": "whole number", "number": "number"}

// join names a property inside a path: "scope.module".
func join(path, name string) string {
	if path == "" {
		return name
	}
	return path + "." + name
}

func propertyNames(schema Schema) []string {
	var names []string
	for name := range schema.Properties {
		names = append(names, name)
	}
	sort.Strings(names)
	return names
}
