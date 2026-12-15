package main

import (
	"encoding/json"
	"regexp"
	"strings"

	"multi_agent/internal/llm"
)

// The sources a test name can come from, in the manager's conversation.
const (
	sourceRoleText     = "role-text"     // the task and the worker roles in the first message (names ModularityTests)
	sourceRepairReport = "repair-report" // what the team reported before a repair
	sourceRIContext    = "ri-context"    // the facts the Repository Intelligence prepared
	sourceUserText     = "user-text"     // a later user message, e.g. the arbiter's answer
	sourceEarlierPlan  = "earlier-plan"  // a plan of an earlier planning of the same task
	sourceNone         = "none"          // nowhere before the plan: the model's own choice
)

// A source is where a test name appeared first, and for a tool result the
// call that produced it.
type source struct {
	Kind string // one of the constants above, or the tool's name (search_code, ri_tests, ...)
	Call string // the tool call's arguments, for a tool result
}

// A segment is a piece of the conversation the manager saw before its plan.
type segment struct {
	source
	Text string
}

// The headings that start the parts of the first message (agents/loop.go).
var firstMessageParts = []struct {
	heading string
	kind    string
}{
	{"The team worked on this task, and it is not done yet.", sourceRepairReport},
	{"Facts about the repository prepared for this task:", sourceRIContext},
	{"Budget:", sourceRoleText},
}

// segments splits what the manager saw up to message end (exclusive) into
// the parts a test name can come from, in order.
func segments(messages []llm.Message, end int) []segment {
	if len(messages) == 0 {
		return nil
	}
	out := splitFirstMessage(messages[0].Text)
	calls := map[string]llm.ToolCall{}
	for i := 1; i < end && i < len(messages); i++ {
		message := messages[i]
		for _, c := range message.ToolCalls {
			calls[c.ID] = c
		}
		if message.Role == llm.RoleUser && strings.TrimSpace(message.Text) != "" {
			out = append(out, segment{source{Kind: sourceUserText}, message.Text})
		}
		for _, result := range message.ToolResults {
			c := calls[result.CallID]
			if c.Name == "finish" || result.IsError {
				continue // a refused plan is the model's own text; an error names nothing found
			}
			out = append(out, segment{source{Kind: c.Name, Call: compact(c.Arguments)}, result.Content})
		}
	}
	return out
}

func splitFirstMessage(text string) []segment {
	type cut struct {
		at   int
		kind string
	}
	cuts := []cut{{0, sourceRoleText}}
	for _, part := range firstMessageParts {
		if at := strings.Index(text, part.heading); at > 0 {
			cuts = append(cuts, cut{at, part.kind})
		}
	}
	// the headings appear in this order in every first message; sort anyway
	for i := 1; i < len(cuts); i++ {
		for j := i; j > 0 && cuts[j].at < cuts[j-1].at; j-- {
			cuts[j], cuts[j-1] = cuts[j-1], cuts[j]
		}
	}
	var out []segment
	for i, c := range cuts {
		end := len(text)
		if i+1 < len(cuts) {
			end = cuts[i+1].at
		}
		out = append(out, segment{source{Kind: c.kind}, text[c.at:end]})
	}
	return out
}

// firstSource is the first segment that names the test class, by its simple
// name as a word ("MediaControllerTest", ".../MediaControllerTest.java").
func firstSource(simple string, segs []segment, earlier map[string]bool) source {
	pattern := regexp.MustCompile(`\b` + regexp.QuoteMeta(simple) + `\b`)
	for _, s := range segs {
		if pattern.MatchString(s.Text) {
			return s.source
		}
	}
	if earlier[simple] {
		return source{Kind: sourceEarlierPlan}
	}
	return source{Kind: sourceNone}
}

func compact(raw json.RawMessage) string {
	var v any
	if json.Unmarshal(raw, &v) != nil {
		return string(raw)
	}
	data, _ := json.Marshal(v)
	s := string(data)
	if len(s) > 120 {
		s = s[:117] + "..."
	}
	return s
}
