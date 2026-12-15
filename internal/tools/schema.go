package tools

// Schema describes the arguments of a tool as JSON Schema. Every LLM
// provider takes JSON Schema for tool arguments, so the same schema works
// for all of them; the llm package only wraps it in the provider's format.
//
//	Object(map[string]Schema{
//		"path": String("A file, relative to the project root."),
//	}, "path")
type Schema struct {
	Type        string            `json:"type"`
	Description string            `json:"description,omitempty"`
	Properties  map[string]Schema `json:"properties,omitzero"` // objects always have it, also when empty
	Required    []string          `json:"required,omitempty"`
	Items       *Schema           `json:"items,omitempty"`
	Enum        []string          `json:"enum,omitempty"`
	Minimum     *int              `json:"minimum,omitempty"`

	// AdditionalProperties is false for objects: the model may only send
	// the arguments the schema names.
	AdditionalProperties *bool `json:"additionalProperties,omitempty"`
}

// Object is the schema of a JSON object with the given properties; the
// names in required must be sent.
func Object(properties map[string]Schema, required ...string) Schema {
	closed := false
	if properties == nil {
		properties = map[string]Schema{} // some providers need "properties" on every object
	}
	return Schema{Type: "object", Properties: properties, Required: required, AdditionalProperties: &closed}
}

// String is the schema of a string argument.
func String(description string) Schema {
	return Schema{Type: "string", Description: description}
}

// Integer is the schema of a whole number that is at least minimum.
func Integer(description string, minimum int) Schema {
	return Schema{Type: "integer", Description: description, Minimum: &minimum}
}

// Boolean is the schema of a true/false argument.
func Boolean(description string) Schema {
	return Schema{Type: "boolean", Description: description}
}

// Enum is the schema of a string that must be one of the values.
func Enum(description string, values ...string) Schema {
	return Schema{Type: "string", Description: description, Enum: values}
}

// Array is the schema of a list of items.
func Array(description string, items Schema) Schema {
	return Schema{Type: "array", Description: description, Items: &items}
}
