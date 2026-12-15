package trace

import (
	"encoding/json"
	"fmt"
	"strings"
)

// maxResultLines is how much of a tool result trace.md shows; the whole
// result is in trace.jsonl.
const maxResultLines = 40

// Markdown writes the events of a run as a readable story: one section per
// agent task start, one per model call with its tool calls and their
// results, and the plan, state changes, raw files, diff and evaluation in
// between, all in the order they happened.
func Markdown(events []Event) string {
	var text strings.Builder
	text.WriteString("# Trace of a run\n\n")
	text.WriteString("Every event of the run, in order. The full data is in `trace.jsonl`; long tool results are cut here.\n")
	for _, event := range events {
		at := event.Time.Format("15:04:05")
		switch event.Kind {
		case KindRunStarted:
			fmt.Fprintf(&text, "\n## %s · run started\n\n", at)
			writeJSON(&text, event.Data)
		case KindTaskStarted:
			fmt.Fprintf(&text, "\n## %s · %s (%s) starts\n\n", at, event.Task, event.Role)
			fmt.Fprintf(&text, "**Tools:** %s\n\n", strings.Join(event.Tools, ", "))
			writeDetails(&text, "Instructions (system prompt)", event.System)
			writeDetails(&text, "First message (task, prepared facts, budget)", event.Message)
		case KindModelCall:
			fmt.Fprintf(&text, "\n### %s · %s step %d · %.1f s · %s · stop: %s\n\n", at, event.Task, event.Step, event.Seconds,
				tokens(event), event.Status)
			if event.Text != "" {
				text.WriteString(quote(event.Text) + "\n\n")
			}
			for _, call := range event.ToolCalls {
				fmt.Fprintf(&text, "- calls **%s** `%s`\n", call.Name, oneLine(string(call.Arguments)))
			}
		case KindToolCall:
			marker := "result"
			if event.IsError {
				marker = "**error**"
			}
			fmt.Fprintf(&text, "\n%s of **%s** (%.1f s):\n\n", marker, event.Tool, event.Seconds)
			writeBlock(&text, "text", cut(event.Result))
		case KindTaskEnded:
			fmt.Fprintf(&text, "\n**%s ended: %s** after %d model calls, %.0f s, %s", event.Task, event.Status, event.Step,
				event.Seconds, tokens(event))
			if event.Reason != "" {
				text.WriteString(" — " + event.Reason)
			}
			text.WriteString("\n")
		case KindTaskState:
			fmt.Fprintf(&text, "\n_%s · %s (%s): %s %s_\n", at, event.Task, event.Role, event.Status, event.Reason)
		case KindPlan:
			fmt.Fprintf(&text, "\n## %s · plan accepted\n\n", at)
			writeJSON(&text, event.Data)
		case KindRaw:
			fmt.Fprintf(&text, "\n<sub>raw HTTP exchange of %s's next step: `%s` · HTTP %s · %.1f s %s</sub>\n", event.Task,
				strings.Join(event.Files, "`, `"), event.Status, event.Seconds, event.Reason)
		case KindDiff:
			fmt.Fprintf(&text, "\n## %s · changes of the team\n\n%s\n", at, event.Text)
			if len(event.Files) > 0 {
				fmt.Fprintf(&text, "\nThe patch: `%s`\n", event.Files[0])
			}
		case KindEvaluation:
			fmt.Fprintf(&text, "\n## %s · evaluation\n\n", at)
			writeJSON(&text, event.Data)
		case KindRunEnded:
			fmt.Fprintf(&text, "\n## %s · run ended\n\n", at)
			writeJSON(&text, event.Data)
		}
	}
	return text.String()
}

func tokens(event Event) string {
	if event.Usage == nil {
		return "no tokens"
	}
	return fmt.Sprintf("%d in (%d cached) / %d out tokens", event.Usage.InputTokens, event.Usage.CachedTokens, event.Usage.OutputTokens)
}

// cut keeps the first maxResultLines lines of a text.
func cut(text string) string {
	lines := strings.Split(text, "\n")
	if len(lines) <= maxResultLines {
		return text
	}
	return strings.Join(lines[:maxResultLines], "\n") +
		fmt.Sprintf("\n... %d more lines in trace.jsonl", len(lines)-maxResultLines)
}

func quote(text string) string {
	return "> " + strings.ReplaceAll(strings.TrimSpace(text), "\n", "\n> ")
}

func oneLine(text string) string {
	text = strings.Join(strings.Fields(text), " ")
	if len(text) > 200 {
		return text[:200] + "..."
	}
	return text
}

func writeDetails(text *strings.Builder, summary, content string) {
	fmt.Fprintf(text, "<details><summary>%s</summary>\n\n", summary)
	writeBlock(text, "text", content)
	text.WriteString("</details>\n\n")
}

func writeBlock(text *strings.Builder, language, content string) {
	// A fence longer than any run of backticks in the content.
	fence := "```"
	for strings.Contains(content, fence) {
		fence += "`"
	}
	fmt.Fprintf(text, "%s%s\n%s\n%s\n", fence, language, strings.TrimRight(content, "\n"), fence)
}

func writeJSON(text *strings.Builder, value any) {
	content, err := json.MarshalIndent(value, "", "  ")
	if err != nil {
		content = []byte(err.Error())
	}
	writeBlock(text, "json", string(content))
}
