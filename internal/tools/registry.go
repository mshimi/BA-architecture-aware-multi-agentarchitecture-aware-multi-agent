package tools

import (
	"bytes"
	"context"
	"encoding/json"
	"fmt"
	"sort"
	"strings"
)

// Catalog holds the tools of a run. Agents never call a tool directly:
// they ask the catalog, which finds the tool by name and counts the call.
type Catalog struct {
	tools map[string]Tool
	stats *Stats
}

// NewCatalog creates a catalog with the given tools.
func NewCatalog(tools ...Tool) *Catalog {
	catalog := &Catalog{tools: map[string]Tool{}, stats: NewStats()}
	for _, tool := range tools {
		catalog.Register(tool)
	}
	return catalog
}

// Register adds a tool. A tool with the same name is replaced.
func (c *Catalog) Register(tool Tool) {
	c.tools[tool.Name()] = tool
}

// Definition is what the model is told about a tool.
type Definition struct {
	Name        string `json:"name"`
	Description string `json:"description"`
	InputSchema Schema `json:"input_schema"`
}

// Definitions returns the tools of the given capabilities, sorted by name.
// A role sees only these tools; with no capability given, all tools.
func (c *Catalog) Definitions(capabilities ...Capability) []Definition {
	var definitions []Definition
	for _, tool := range c.tools {
		if !allowed(tool, capabilities) {
			continue
		}
		definitions = append(definitions, Definition{Name: tool.Name(), Description: tool.Description(), InputSchema: tool.Schema()})
	}
	sort.Slice(definitions, func(i, j int) bool { return definitions[i].Name < definitions[j].Name })
	return definitions
}

// Call runs the tool the model asked for and counts the call. args are
// the arguments as the model sent them (a JSON object). With capabilities
// given, a tool outside them is refused, as for a role that may not use it.
func (c *Catalog) Call(ctx context.Context, name string, args json.RawMessage, capabilities ...Capability) Result {
	tool, found := c.tools[name]
	var result Result
	var capability Capability
	if found {
		capability = tool.Capability()
	}
	switch {
	case !found:
		result = ErrorResult(fmt.Sprintf("there is no tool %q; the tools are: %s", name, strings.Join(c.names(), ", ")))
	case !allowed(tool, capabilities):
		result = ErrorResult(fmt.Sprintf("the tool %q is not available to this role", name))
	default:
		if len(bytes.TrimSpace(args)) == 0 {
			args = json.RawMessage("{}")
		}
		if message := checkArguments(tool.Schema(), args); message != "" {
			result = ErrorResult(message)
		} else {
			result = applyLimit(tool.Call(ctx, args), limitOf(tool))
		}
	}
	c.stats.Record(name, capability, result)
	return result
}

// Capability returns the capability of a tool, e.g. for the agent loop to
// tell a read from a write.
func (c *Catalog) Capability(name string) (Capability, bool) {
	tool, found := c.tools[name]
	if !found {
		return "", false
	}
	return tool.Capability(), true
}

// Limits returns every tool's limit by name (see Limit).
func (c *Catalog) Limits() map[string]Limit {
	limits := map[string]Limit{}
	for name, tool := range c.tools {
		limits[name] = limitOf(tool)
	}
	return limits
}

// Stats returns the counts of all calls so far.
func (c *Catalog) Stats() Snapshot {
	return c.stats.Snapshot()
}

func (c *Catalog) names() []string {
	var names []string
	for name := range c.tools {
		names = append(names, name)
	}
	sort.Strings(names)
	return names
}

func allowed(tool Tool, capabilities []Capability) bool {
	if len(capabilities) == 0 {
		return true
	}
	for _, capability := range capabilities {
		if tool.Capability() == capability {
			return true
		}
	}
	return false
}

// checkArguments compares the names of the model's arguments with the
// tool's schema: every argument must be one the schema names, and every
// required one must be there. The message says what was wrong, for the
// model to correct its call; it is "" when the names are right.
func checkArguments(schema Schema, args json.RawMessage) string {
	var given map[string]json.RawMessage
	if err := json.Unmarshal(args, &given); err != nil {
		return "the arguments must be a JSON object: " + err.Error()
	}
	var allowed []string
	for name := range schema.Properties {
		allowed = append(allowed, name)
	}
	sort.Strings(allowed)
	for name := range given {
		if _, known := schema.Properties[name]; !known {
			return fmt.Sprintf("there is no argument %q; the arguments are: %s", name, strings.Join(allowed, ", "))
		}
	}
	for _, name := range schema.Required {
		if _, found := given[name]; !found {
			return fmt.Sprintf("the argument %q is required", name)
		}
	}
	return ""
}

// DecodeArguments reads the model's arguments into target. Unknown
// arguments are an error, so a misspelled name does not go unnoticed. The
// message says what was wrong, for the model to correct its call.
func DecodeArguments(args json.RawMessage, target any) (string, bool) {
	decoder := json.NewDecoder(bytes.NewReader(args))
	decoder.DisallowUnknownFields()
	if err := decoder.Decode(target); err != nil {
		return "the arguments are not valid: " + err.Error(), false
	}
	return "", true
}
