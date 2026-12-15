package syntax

// Param is one parameter of a method.
type Param struct {
	Name string // "command"
	Type string // as written without annotations, e.g. "CreateOrder" or "List<Line>"
}

// Params splits the raw parameter list of a method into its parameters:
//
//	"@RequestBody @Valid CreateOrder command, final List<Line> lines"
//	-> [{command CreateOrder} {lines List<Line>}]
func (m Method) Params() []Param {
	if m.ParsedParams != nil {
		return m.ParsedParams // read once, when the method was parsed
	}
	return ParseParams(m.Parameters)
}
