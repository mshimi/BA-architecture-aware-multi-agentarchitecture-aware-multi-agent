package agents

import (
	"multi_agent/internal/llm"
	"multi_agent/internal/tools"
)

// LLMTools turns the catalog's definitions into the tools of an LLM request.
func LLMTools(definitions []tools.Definition) []llm.Tool {
	var list []llm.Tool
	for _, definition := range definitions {
		list = append(list, llm.Tool{Name: definition.Name, Description: definition.Description, InputSchema: definition.InputSchema})
	}
	return list
}
