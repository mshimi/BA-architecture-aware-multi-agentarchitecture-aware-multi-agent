package references

// TypeReference says that one type of the project uses another type of the
// project. Library and JDK types are left out.
type TypeReference struct {
	From string // qualified name of the using type
	To   string // qualified name of the used type
	File string // where the use is written
	Line int
	Via  string // how the name was resolved, see the Via constants
}
