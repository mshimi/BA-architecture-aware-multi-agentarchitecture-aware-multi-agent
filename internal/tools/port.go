package tools

import (
	"context"
	"encoding/json"
)

// Tool is one action an LLM can ask for: read a file, search the code,
// ask the Repository Intelligence. Tools are called through a Catalog,
// which checks the name, counts the call and hands over the arguments as
// the model sent them.
type Tool interface {
	// Name is how the model calls the tool, e.g. "read_file".
	Name() string

	// Description tells the model what the tool does and when to use it.
	Description() string

	// Schema describes the arguments, see Schema.
	Schema() Schema

	// Capability groups tools for roles: a role gets the tools of the
	// capabilities it has.
	Capability() Capability

	// Call runs the tool. Arguments the model got wrong, and anything the
	// model can fix, come back as a Result with IsError set and a message
	// that says what to do instead; Call does not return Go errors.
	Call(ctx context.Context, args json.RawMessage) Result
}

// Result is what the model sees after a tool call.
type Result struct {
	// Content is the answer: text or JSON, sized for an LLM prompt.
	Content string

	// IsError is true when the call did not work; Content then says why.
	IsError bool

	// Truncated is true when the catalog cut the result at the tool's limit.
	Truncated bool `json:"-"`

	// Classes are the test classes a test run ran, and Seconds its wall
	// time (run_tests), for the audit trail of the architecture checks.
	Classes []TestClass `json:"-"`
	Seconds float64     `json:"-"`

	// Reads and Writes list the files the call read and changed, for the
	// experiment's counts (see Stats). The model does not see them.
	Reads  []FileRead  `json:"-"`
	Writes []FileWrite `json:"-"`
}

// TestClass is how the tests of one class did in a test run.
type TestClass struct {
	Class  string `json:"class"` // the full name, e.g. "com.shop.ModularityTests"
	Tests  int    `json:"tests"`
	Failed int    `json:"failed"`
}

// FileWrite is one file a tool call changed, and how many lines.
type FileWrite struct {
	Path    string // relative to the project root, with "/" separators
	Added   int    // lines written
	Removed int    // lines replaced or deleted
}

// FileRead is one file a tool call read, and how many of its lines.
type FileRead struct {
	Path  string // relative to the project root, with "/" separators
	Lines int
}

// Capability is a group of tools that a role can be given.
type Capability string

const (
	// CapabilityRead: list, read and search the project's files.
	CapabilityRead Capability = "read"

	// CapabilityRepositoryIntelligence: ask the Repository Intelligence
	// for modules, methods, endpoints, traces and tests.
	CapabilityRepositoryIntelligence Capability = "repository_intelligence"

	// CapabilityArchitecture: ask whether the module rules are broken
	// (ri_violations). Roles with the Repository Intelligence have it too;
	// in the gate condition the coder has only this one of the RI's tools.
	CapabilityArchitecture Capability = "architecture"

	// CapabilityWrite: change the project's files.
	CapabilityWrite Capability = "write"

	// CapabilityExecute: build the project and run its tests, with the
	// project's own build tool and nothing else.
	CapabilityExecute Capability = "execute"
)

// ErrorResult is a Result that tells the model what went wrong.
func ErrorResult(message string) Result {
	return Result{Content: message, IsError: true}
}
