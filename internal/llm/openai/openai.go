// Package openai is the adapter for OpenAI's Chat Completions API, which
// OpenAI-compatible servers offer too (see llm.Config.BaseURL).
package openai

import (
	"context"
	"encoding/json"
	"fmt"
	"strings"

	"multi_agent/internal/llm"
)

const defaultURL = "https://api.openai.com/v1"

// Client calls the Chat Completions API. It implements llm.LLM.
type Client struct {
	model   string
	apiKey  string
	baseURL string
}

// New creates a client for the model in config.
func New(config llm.Config) *Client {
	baseURL := config.BaseURL
	if baseURL == "" {
		baseURL = defaultURL
	}
	return &Client{model: config.Model, apiKey: config.APIKey, baseURL: strings.TrimRight(baseURL, "/")}
}

// --- the API's JSON --------------------------------------------------------------

type request struct {
	Model               string    `json:"model"`
	MaxCompletionTokens int       `json:"max_completion_tokens"`
	Messages            []message `json:"messages"`
	Tools               []tool    `json:"tools,omitempty"`
}

type message struct {
	Role       string     `json:"role"`    // "system", "user", "assistant", "tool"
	Content    *string    `json:"content"` // null for an assistant message with only tool calls
	ToolCalls  []toolCall `json:"tool_calls,omitempty"`
	ToolCallID string     `json:"tool_call_id,omitempty"` // tool messages
}

type toolCall struct {
	ID       string `json:"id"`
	Type     string `json:"type"` // "function"
	Function struct {
		Name      string `json:"name"`
		Arguments string `json:"arguments"` // a JSON object, as a string
	} `json:"function"`
}

type tool struct {
	Type     string   `json:"type"` // "function"
	Function function `json:"function"`
}

type function struct {
	Name        string `json:"name"`
	Description string `json:"description"`
	Parameters  any    `json:"parameters"`
}

type response struct {
	Choices []struct {
		Message struct {
			Content   *string    `json:"content"`
			Refusal   *string    `json:"refusal"`
			ToolCalls []toolCall `json:"tool_calls"`
		} `json:"message"`
		FinishReason string `json:"finish_reason"`
	} `json:"choices"`
	Usage struct {
		PromptTokens        int `json:"prompt_tokens"`
		CompletionTokens    int `json:"completion_tokens"`
		PromptTokensDetails struct {
			CachedTokens int `json:"cached_tokens"`
		} `json:"prompt_tokens_details"`
	} `json:"usage"`
}

// --- Complete ------------------------------------------------------------------

// Complete sends the conversation to the Chat Completions API.
func (c *Client) Complete(ctx context.Context, conversation llm.Request) (llm.Response, error) {
	body, err := c.toRequest(conversation)
	if err != nil {
		return llm.Response{}, err
	}
	headers := map[string]string{"Authorization": "Bearer " + c.apiKey}
	var answer response
	if err := llm.PostJSON(ctx, "openai", c.baseURL+"/chat/completions", headers, body, &answer); err != nil {
		return llm.Response{}, err
	}
	return fromResponse(answer)
}

// toRequest writes the conversation in the API's form.
func (c *Client) toRequest(conversation llm.Request) (request, error) {
	body := request{Model: c.model, MaxCompletionTokens: conversation.MaxTokens}
	if body.MaxCompletionTokens == 0 {
		body.MaxCompletionTokens = llm.DefaultMaxTokens
	}
	if conversation.System != "" {
		body.Messages = append(body.Messages, message{Role: "system", Content: text(conversation.System)})
	}
	for _, definition := range conversation.Tools {
		body.Tools = append(body.Tools, tool{Type: "function",
			Function: function{Name: definition.Name, Description: definition.Description, Parameters: definition.InputSchema}})
	}
	for i, turn := range conversation.Messages {
		if turn.Text == "" && len(turn.ToolCalls) == 0 && len(turn.ToolResults) == 0 {
			return request{}, fmt.Errorf("openai: message %d has no text, tool calls or tool results", i+1)
		}
		switch turn.Role {
		case llm.RoleAssistant:
			answer := message{Role: "assistant"}
			if turn.Text != "" {
				answer.Content = text(turn.Text)
			}
			for _, call := range turn.ToolCalls {
				var wire toolCall
				wire.ID, wire.Type = call.ID, "function"
				wire.Function.Name = call.Name
				wire.Function.Arguments = string(call.Arguments)
				answer.ToolCalls = append(answer.ToolCalls, wire)
			}
			body.Messages = append(body.Messages, answer)
		default:
			// Each tool result is a message of its own. There is no error
			// flag, so the content says it.
			for _, result := range turn.ToolResults {
				content := result.Content
				if result.IsError {
					content = "ERROR: " + content
				}
				body.Messages = append(body.Messages, message{Role: "tool", ToolCallID: result.CallID, Content: text(content)})
			}
			if turn.Text != "" {
				body.Messages = append(body.Messages, message{Role: "user", Content: text(turn.Text)})
			}
		}
	}
	return body, nil
}

// text is a string for a field that may be null.
func text(s string) *string {
	return &s
}

// fromResponse reads the API's answer into the provider-neutral form.
func fromResponse(answer response) (llm.Response, error) {
	if len(answer.Choices) == 0 {
		return llm.Response{}, fmt.Errorf("openai: the answer has no choices")
	}
	choice := answer.Choices[0]
	result := llm.Response{Message: llm.Message{Role: llm.RoleAssistant}}
	if choice.Message.Content != nil {
		result.Message.Text = *choice.Message.Content
	}
	for _, call := range choice.Message.ToolCalls {
		arguments := json.RawMessage(call.Function.Arguments)
		if strings.TrimSpace(call.Function.Arguments) == "" {
			arguments = json.RawMessage("{}")
		}
		result.Message.ToolCalls = append(result.Message.ToolCalls, llm.ToolCall{ID: call.ID, Name: call.Function.Name, Arguments: arguments})
	}

	switch choice.FinishReason {
	case "stop":
		result.StopReason = llm.StopEnd
	case "tool_calls":
		result.StopReason = llm.StopToolUse
	case "length":
		result.StopReason = llm.StopMaxTokens
	case "content_filter":
		result.StopReason = llm.StopRefusal
	default:
		result.StopReason = llm.StopOther
	}
	if choice.Message.Refusal != nil {
		result.Message.Text = *choice.Message.Refusal
		result.StopReason = llm.StopRefusal
	}

	// prompt_tokens already holds the cached tokens.
	result.Usage = llm.Usage{
		InputTokens:  answer.Usage.PromptTokens,
		CachedTokens: answer.Usage.PromptTokensDetails.CachedTokens,
		OutputTokens: answer.Usage.CompletionTokens,
	}
	return result, nil
}
