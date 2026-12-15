package agents

import (
	"multi_agent/internal/llm"
)

// ResultAnswered returns the conversation of a finished task with the
// loop's answer to its accepted result replaced by text: for a task that
// goes on with Task.Continue because its result was a question, e.g. a
// planning that asked the arbiter; text says that the answer follows. The
// given messages are copied, not changed.
func ResultAnswered(messages []llm.Message, text string) []llm.Message {
	result := append([]llm.Message(nil), messages...)
	if len(result) == 0 {
		return result
	}
	last := &result[len(result)-1]
	answers := append([]llm.ToolResult(nil), last.ToolResults...)
	for i := range answers {
		if answers[i].Content == resultAccepted {
			answers[i].Content = text
		}
	}
	last.ToolResults = answers
	return result
}
