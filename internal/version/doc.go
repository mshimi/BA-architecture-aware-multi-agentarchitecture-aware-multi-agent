// Package version names the program that produced a record: the harness
// version and three hashes, computed when a run starts. The package knows
// no other layer: cmd gives it the prompts and the settings as plain data
// (Prompt, Settings), and it hashes them.
//
//   - PromptHash covers every prompt template: the manager's instructions,
//     planning, repair and arbiter messages, every role's texts, the loop's
//     own words and every tool's description and schema.
//   - ConfigHash covers the limits that change behaviour: budgets, retries,
//     repairs, the arbiter's allowance, the tool and step limits, the test
//     run guard and the answer size, as the run was made with them.
//   - TaskSetHash covers the task set in use: task texts, patches, hidden
//     tests, golden files and the pinned commit.
//
// The 5x series of 2026-10-10 changed three times while it ran, and two
// of the three changes were not prompts (the evaluator, the task set): a
// prompt hash alone would not have shown them. With the three hashes in
// every record, cmd/metrics refuses to mix records of different programs.
package version
