// Package taskcontext builds the TaskContext: the facts about the
// repository that an agent gets before it starts a task (Prepared Context
// Mode, blueprint §42–44; research plan §44–51).
//
// The context is not a source dump. It names the types the task is about
// with their methods, files and lines, the modules they belong to with the
// modules around them and what those expose, the broken architecture
// rules there, and the tests that reach the named code. The agent reads
// the code itself, and may still search: the context is a head start, not
// a fence.
//
// Everything is deterministic: the same task on the same repository gives
// the same context. A Budget keeps it small; what does not fit is left out
// in reverse order of the ranking (see Build).
//
// Questions adds, for a role that explores before it plans, the ri_
// questions that fit the task, with their arguments.
package taskcontext
