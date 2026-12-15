package flow

import (
	"go/types"
)

// Sources returns the expressions that can flow into a variable.
func (v *Values) Sources(object types.Object) []Source {
	return v.sources[object]
}
