// Package anthropic is the adapter for Anthropic's Messages API.
package anthropic

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"

	"multi_agent/internal/llm"
)

const (
	defaultURL = "https://api.anthropic.com"
	apiVersion = "2023-06-01"
)

// Client calls the Messages API. It implements llm.LLM.
type Client struct {
	model   string
	apiKey  string
	baseURL string
	effort  string
}

// New creates a client for the model in config.
func New(config llm.Config) *Client {
	baseURL := config.BaseURL
	if baseURL == "" {
		baseURL = defaultURL
	}
	return &Client{model: config.Model, apiKey: config.APIKey, baseURL: strings.TrimRight(baseURL, "/"), effort: config.Effort}
}

// --- the API's JSON --------------------------------------------------------------

type request struct {
	Model        string        `json:"model"`
	MaxTokens    int           `json:"max_tokens"`
	System       []block       `json:"system,omitempty"`
	Messages     []message     `json:"messages"`
	Tools        []tool        `json:"tools,omitempty"`
	OutputConfig *outputConfig `json:"output_config,omitempty"`
}

// outputConfig sets how much a thinking model thinks.
type outputConfig struct {
	Effort string `json:"effort"` // "low", "medium", "high"
}

// message is one turn. Its content is blocks, and in an assistant turn
// first the thinking blocks as the API sent them (json.RawMessage).
type message struct {
	Role    string `json:"role"`
	Content []any  `json:"content"`
}

// block is one content block; Type says which fields it uses.
type block struct {
	Type string `json:"type"` // "text", "tool_use", "tool_result"

	Text string `json:"text,omitempty"` // text

	ID    string          `json:"id,omitempty"`    // tool_use
	Name  string          `json:"name,omitempty"`  // tool_use
	Input json.RawMessage `json:"input,omitempty"` // tool_use

	ToolUseID string `json:"tool_use_id,omitempty"` // tool_result
	Content   string `json:"content,omitempty"`     // tool_result
	IsError   bool   `json:"is_error,omitempty"`    // tool_result

	CacheControl *cacheControl `json:"cache_control,omitempty"`
}

// cacheControl marks the end of a prompt prefix the API keeps in its cache.
type cacheControl struct {
	Type string `json:"type"` // "ephemeral"
}

type tool struct {
	Name        string `json:"name"`
	Description string `json:"description"`
	InputSchema any    `json:"input_schema"`
}

type response struct {
	Content    []json.RawMessage `json:"content"` // blocks; thinking blocks are kept as they are
	StopReason string            `json:"stop_reason"`
	Usage      struct {
		InputTokens              int `json:"input_tokens"`
		OutputTokens             int `json:"output_tokens"`
		CacheCreationInputTokens int `json:"cache_creation_input_tokens"`
		CacheReadInputTokens     int `json:"cache_read_input_tokens"`
	} `json:"usage"`
}

// --- Complete ------------------------------------------------------------------

// Complete sends the conversation to the Messages API.
func (c *Client) Complete(ctx context.Context, conversation llm.Request) (llm.Response, error) {
	body, err := c.toRequest(conversation)
	if err != nil {
		return llm.Response{}, err
	}
	headers := map[string]string{"x-api-key": c.apiKey, "anthropic-version": apiVersion}
	var answer response
	if err := llm.PostJSON(ctx, "anthropic", c.baseURL+"/v1/messages", headers, body, &answer); err != nil {
		return llm.Response{}, err
	}
	return fromResponse(answer), nil
}

// toRequest writes the conversation in the API's form. The prompt is
// cached up to the system text (the tools come before it) and up to the
// last message, so the next step of an agent reads the same prefix from
// the cache.
func (c *Client) toRequest(conversation llm.Request) (request, error) {
	body := request{Model: c.model, MaxTokens: conversation.MaxTokens}
	if body.MaxTokens == 0 {
		body.MaxTokens = llm.DefaultMaxTokens
	}
	effort := conversation.Effort // the role's, when the runtime routes efforts per role
	if effort == "" {
		effort = c.effort
	}
	if effort != "" {
		body.OutputConfig = &outputConfig{Effort: effort}
	}
	if conversation.System != "" {
		body.System = []block{{Type: "text", Text: conversation.System, CacheControl: &cacheControl{Type: "ephemeral"}}}
	}
	for _, definition := range conversation.Tools {
		body.Tools = append(body.Tools, tool{Name: definition.Name, Description: definition.Description, InputSchema: definition.InputSchema})
	}
	for i, turn := range conversation.Messages {
		var blocks []any
		// Thinking comes first in an assistant message, unchanged: the API
		// checks it, and a thinking model needs it back with the tool results.
		for _, thinking := range turn.Thinking {
			blocks = append(blocks, thinking)
		}
		// Tool results come first in a user message, as the API demands.
		for _, result := range turn.ToolResults {
			blocks = append(blocks, block{Type: "tool_result", ToolUseID: result.CallID, Content: result.Content, IsError: result.IsError})
		}
		if turn.Text != "" {
			blocks = append(blocks, block{Type: "text", Text: turn.Text})
		}
		for _, call := range turn.ToolCalls {
			input := call.Arguments
			if len(input) == 0 {
				input = json.RawMessage("{}")
			}
			blocks = append(blocks, block{Type: "tool_use", ID: call.ID, Name: call.Name, Input: input})
		}
		if len(blocks) == 0 {
			return request{}, fmt.Errorf("anthropic: message %d has no text, tool calls or tool results", i+1)
		}
		body.Messages = append(body.Messages, message{Role: string(turn.Role), Content: blocks})
	}
	// The last message is the user's (the API refuses to continue an
	// assistant turn), so its last block is one of ours, not a thinking block.
	if count := len(body.Messages); count > 0 {
		last := body.Messages[count-1].Content
		if ours, ok := last[len(last)-1].(block); ok {
			ours.CacheControl = &cacheControl{Type: "ephemeral"}
			last[len(last)-1] = ours
		}
	}
	return body, nil
}

// fromResponse reads the API's answer into the provider-neutral form.
func fromResponse(answer response) llm.Response {
	result := llm.Response{Message: llm.Message{Role: llm.RoleAssistant}}
	var texts []string
	for _, raw := range answer.Content {
		var content block
		if json.Unmarshal(raw, &content) != nil {
			continue
		}
		switch content.Type {
		case "text":
			texts = append(texts, content.Text)
		case "tool_use":
			result.Message.ToolCalls = append(result.Message.ToolCalls, llm.ToolCall{ID: content.ID, Name: content.Name, Arguments: content.Input})
		case "thinking", "redacted_thinking":
			result.Message.Thinking = append(result.Message.Thinking, raw)
		}
	}
	result.Message.Text = strings.Join(texts, "\n")

	switch answer.StopReason {
	case "end_turn", "stop_sequence":
		result.StopReason = llm.StopEnd
	case "tool_use":
		result.StopReason = llm.StopToolUse
	case "max_tokens":
		result.StopReason = llm.StopMaxTokens
	case "refusal":
		result.StopReason = llm.StopRefusal
	default:
		result.StopReason = llm.StopOther
	}

	// input_tokens leaves out the tokens written to and read from the
	// cache; llm.Usage counts all tokens the model read.
	usage := answer.Usage
	result.Usage = llm.Usage{
		InputTokens:  usage.InputTokens + usage.CacheCreationInputTokens + usage.CacheReadInputTokens,
		CachedTokens: usage.CacheReadInputTokens,
		OutputTokens: usage.OutputTokens,
	}
	return result
}
