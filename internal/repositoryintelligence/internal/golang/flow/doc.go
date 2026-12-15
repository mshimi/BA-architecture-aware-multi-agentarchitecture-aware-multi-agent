// Package flow builds the call graph of a Go program and the value flow
// behind it: which functions a variable or field can hold (FuncsOf) and
// which strings an expression can have (StringsOf). The call graph and the
// value flow use each other, so they are one folder; each public function
// or method has its own file.
package flow
