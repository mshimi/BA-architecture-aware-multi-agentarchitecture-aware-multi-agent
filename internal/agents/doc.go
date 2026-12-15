// Package agents contains the Agent Runtime and the worker roles
// (blueprint §28–29).
//
// One loop runs every role (Runtime.Run): the model gets the task, the
// facts prepared for it, its budget, and the tools of its role; it calls
// tools, sees their results, and goes on until it hands in its result with
// the finish tool. Every tool call goes through the catalog with the role's
// capabilities (the permission check). The result is checked against the
// role's schema before anyone uses it; an invalid one goes back to the
// model to correct (blueprint §34).
//
// A task ends when the result is accepted, or when its budget (steps,
// tokens, time) is used up, the model refuses, or the model cannot be
// reached; Outcome says which, with the steps, tokens and tool calls.
//
// The loop decides by a role's capabilities and a tool's capability, never
// by their names: which guards a test run gets (callinfo.go), when the
// module rules are checked (gate.go), which text a task's first message
// has (facts.go). The layers above read a result through result.go.
//
//   - task.go: Role, Budget, Task, Outcome;
//   - loop.go: the loop;
//   - roles.go: Coder and Tester with their results;
//   - result.go: the status, summary and failures of a result;
//   - continue.go: a conversation continued after its result was a question;
//   - context.go: the prepared context of a task (ContextProvider);
//   - gate.go: the checks of the module rules;
//   - toolcalls.go: the bridge between the tool catalog and the llm types.
package agents
