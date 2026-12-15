// Package architecture holds the rules of the program's layers and the test
// that checks them (architecture_test.go), the way Spring Modulith's
// ApplicationModules.verify() checks a Java modulith.
//
// The layers (cmd, manager, orchestration, agents, repositoryintelligence,
// tools, llm, persistence, telemetry with trace and version, benchmark) form
// a graph without cycles. What keeps them replaceable:
//
//  1. A layer may use the plain data types of the layers below it (llm.Usage,
//     tools.Capability, agents.Outcome). Behaviour crosses a boundary only
//     through an interface the caller declares (llm.LLM, orchestration.Worker,
//     manager.Executor, ...), so that the caller can be given another
//     implementation.
//  2. No layer imports a layer above it or an adapter of a sibling; only cmd
//     imports telemetry, trace, version and persistence.
//  3. No layer names what belongs to another layer with a string literal
//     (roles, tools, states): the owner exports the constant, or passes the
//     decision along as data.
//  4. Data that crosses a boundary is a typed struct declared by the receiver,
//     filled by cmd; no JSON that one layer writes and another decodes by
//     field name.
//  5. rules.go lists, for every package, the packages it may import; the
//     test reads the real imports with go list and fails on every other
//     edge. A new package has to be added to the list.
//
// The test can only check imports (rules 1, 2 and 5); 3 and 4 are reviewed.
package architecture
