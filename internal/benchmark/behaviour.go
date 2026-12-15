package benchmark

import "strings"

// IsBehaviourClass says whether a hidden test class drives the running
// application (a @SpringBootTest with a fixture and an operation) rather
// than reading the module structure: by the naming convention of the task
// sets, its simple name ends in BehaviorTests. Only a behaviour method
// writes stages, and only for one does a failure before the operation
// stage mean "unknown" rather than "lost".
func IsBehaviourClass(class string) bool {
	simple := class[strings.LastIndex(class, ".")+1:]
	return strings.HasSuffix(simple, "BehaviorTests")
}
