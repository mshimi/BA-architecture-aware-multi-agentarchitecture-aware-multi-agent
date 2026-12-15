// Package provider picks the adapter for the provider named in the
// configuration.
package provider

import (
	"fmt"

	"multi_agent/internal/llm"
	"multi_agent/internal/llm/anthropic"
	"multi_agent/internal/llm/openai"
)

// New returns the language model of config.Provider.
func New(config llm.Config) (llm.LLM, error) {
	if config.Model == "" {
		return nil, fmt.Errorf("llm: no model is configured")
	}
	switch config.Provider {
	case "anthropic":
		return anthropic.New(config), nil
	case "openai":
		return openai.New(config), nil
	}
	return nil, fmt.Errorf("llm: unknown provider %q; known are anthropic and openai", config.Provider)
}
