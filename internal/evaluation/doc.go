// Package evaluation checks the project after a user task (research plan
// §70): does it build, do the tests pass, the hidden tests of a benchmark
// task included, did the change break architecture rules, and which files
// changed against what the plans named. It is deterministic, costs no
// tokens, and is the same in both conditions of the experiment.
//
// The package acts on the project (it runs the build and the tests, copies
// the hidden tests in, asks git and the Repository Intelligence); the
// telemetry only records its Quality. It knows nothing of the team: the
// files the plans named come in as a list.
//
//   - evaluator.go: Evaluator, what an evaluation needs;
//   - evaluate.go: Evaluate, the check itself;
//   - quality.go: Quality, its result, and Passed;
//   - violations.go: the architecture rules broken now, as the gate sees them;
//   - changedfiles.go: the files the team changed or created, from git;
//   - git.go: one git command in the project.
package evaluation
