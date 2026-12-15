// Package trace saves everything a run of the team does, step by step, so
// a run can be followed and checked afterwards:
//
//	trace.jsonl   one event per line, written while the run happens, so it
//	              survives a crash: the run's settings, each agent task with
//	              its instructions, tools and first message, every model
//	              call (time, duration, tokens, text, tool calls), every tool
//	              call (arguments, result, duration), state changes, plans,
//	              the evaluation, and the end
//	raw/          with -trace-raw: every HTTP request to the provider and its
//	              answer, byte for byte (without the headers, which hold the
//	              API key)
//	diff.patch    what the team changed in the project
//	trace.md      the same, as a readable story (Markdown)
//
// The Data of the run's own events (run_started, evaluation, run_ended)
// are the structs of payloads.go, which cmd fills; the trace reads only
// them and its own CheckData, never another layer's types by field name.
package trace
