package llm

import "context"

// LLM is a language model behind a provider's API (blueprint §33). The
// adapters in the folders anthropic and openai implement it; provider.New
// picks one from the Config.
type LLM interface {
	// Complete sends the conversation and returns the model's next
	// message: text, tool calls, or both. A tool call is answered with a
	// ToolResult in the next user message.
	Complete(ctx context.Context, request Request) (Response, error)
}

// Config holds the settings for the language model.
type Config struct {
	Provider string // "anthropic" or "openai"
	Model    string
	APIKey   string

	// BaseURL replaces the provider's address, e.g. for an OpenAI-compatible
	// local server or for tests. Optional.
	BaseURL string

	// Effort says how much a thinking model thinks: "low", "medium" or
	// "high" (Anthropic's output_config.effort, e.g. for Claude Haiku 5.5).
	// Empty sends nothing, for models without the setting (Claude Haiku 4.5).
	Effort string
}
