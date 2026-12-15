// Package llm contains the interface to the language model (blueprint
// §33–34) and what every provider has in common.
//
//   - port.go: the LLM interface (Complete) and Config;
//   - request.go: the provider-neutral conversation: messages, the tools the
//     model may call, its tool calls, and the tool results that answer them;
//   - response.go: the answer, why the model stopped, and the token usage,
//     counted the same way for every provider;
//   - http.go: one POST with retries when the provider is busy, and
//     APIError for its error answers.
//
// The adapters are in folders, as in the blueprint:
//
//   - anthropic: the Messages API. Tool results are tool_result blocks with
//     is_error; the system text (and the tools before it) and the last
//     message are marked for the prompt cache;
//   - openai: the Chat Completions API, also of OpenAI-compatible servers.
//     Tool results are tool messages; there is no error flag, so a failed
//     result starts with "ERROR: ";
//   - provider: New picks the adapter from Config.Provider.
//
// The package does not know the tools package: the agents package turns
// tool definitions and results into llm types (see agents.LLMTools).
package llm
