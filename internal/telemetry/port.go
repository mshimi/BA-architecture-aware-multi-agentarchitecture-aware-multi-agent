// Package telemetry measures the experiment (blueprint §3, research plan
// §65–70): for every user task the tokens, the exploration of each agent,
// the size of the prepared contexts, and the quality of the result; and it
// sums them up per condition, with the main measure "tokens per
// successfully completed task" (research concept §17).
//
// The telemetry is an outermost observer: it reads the types of the layers
// it measures (the manager's report, the agents' outcomes, the evaluation's
// Quality) and never acts on the project; the checks themselves are the
// evaluation package's.
//
//   - events.go: TaskRecord, AgentRecord;
//   - collect.go: Collect builds the record from the manager's report and
//     the evaluation's Quality;
//   - port.go, jsonl.go: Sink, and JSONLines, which appends one record per
//     line to a file (the blueprint planned SQLite; it needs a driver
//     outside the standard library, and a JSON Lines file reads into any
//     analysis tool);
//   - summary.go: Summarize and Markdown, the comparison of the conditions.
package telemetry

// Sink keeps task records.
type Sink interface {
	Record(record TaskRecord) error
}
