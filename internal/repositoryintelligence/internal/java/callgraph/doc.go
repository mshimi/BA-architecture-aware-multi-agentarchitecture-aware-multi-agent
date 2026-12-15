// Package callgraph resolves the calls in parsed files to the methods they
// reach: receiver types, lambda and stream element types, overloads,
// library return types and overriding methods. New builds the graph; each
// public method is in its own file.
package callgraph
