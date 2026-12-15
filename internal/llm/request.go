package llm

import "encoding/json"

// Request is one call to the model: the conversation so far and the tools
// the model may call.
type Request struct {
	System    string // instructions for the role
	Messages  []Message
	Tools     []Tool
	MaxTokens int // the most tokens the answer may have; 0 means DefaultMaxTokens

	// Effort is how much a thinking model thinks for this request ("low",
	// "medium", "high"); empty uses the client's (Config.Effort). The agent
	// runtime sets it per role.
	Effort string
}

// DefaultMaxTokens is the size of an answer unless a request asks for
// another: enough for a plan or a patch with several edits, and for the
// thinking before it, which counts toward the limit on models that think.
const DefaultMaxTokens = 16000

// Role says who wrote a message.
type Role string

const (
	RoleUser      Role = "user"
	RoleAssistant Role = "assistant"
)

// Message is one turn of the conversation, the same for every provider.
// An assistant message may ask for tool calls; the user message after it
// answers each of them with a ToolResult.
type Message struct {
	Role        Role
	Text        string
	ToolCalls   []ToolCall   // assistant only
	ToolResults []ToolResult // user only

	// Thinking are the provider's thinking blocks of an assistant message,
	// exactly as the provider sent them. A model that thinks before it calls
	// tools (Anthropic's adaptive thinking) needs them back unchanged in the
	// later requests of the conversation. Other providers leave it empty.
	Thinking []json.RawMessage
}

// Tool is a tool the model may call: its name, what it does, and the JSON
// Schema of its arguments (tools.Definition has the same fields).
type Tool struct {
	Name        string
	Description string
	InputSchema any // marshals to a JSON Schema object
}

// ToolCall is the model asking for a tool.
type ToolCall struct {
	ID        string          // the provider's id; the ToolResult refers to it
	Name      string          // the tool's name
	Arguments json.RawMessage // a JSON object, as the model wrote it
}

// ToolResult answers a ToolCall.
type ToolResult struct {
	CallID  string // ToolCall.ID
	Content string
	IsError bool
}
