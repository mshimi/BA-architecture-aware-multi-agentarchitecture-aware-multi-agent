package testsupport

// Sample is a cloned open source project the tests run on.
type Sample struct {
	Name     string
	Language string // "java" or "go"
	Path     string // where it is cloned on this machine
	Commit   string // the pinned commit: the goldens were made at this commit
}

// samples are all sample projects. The goldens of the regression tests and
// the hand-checked expectations of the sample tests belong to these
// commits.
var samples = []Sample{
	{"notjusttours", "java", `D:\programmierung\java\notjusttours\demo`, "50f93f70"},
	{"spring-modulith-with-ddd", "java", `D:\programmierung\java\modulith-samples\spring-modulith-with-ddd`, "bbbabe0"},
	{"spring-modular-monolith", "java", `D:\programmierung\java\modulith-samples\spring-modular-monolith`, "2933f5f"},
	{"meridian-erp", "java", `D:\programmierung\java\modulith-samples\meridian-erp`, "b56d2df"},
	{"go-backend-architecture", "go", `D:\programmierung\go-samples\go-backend-architecture`, "1e59cf1"},
	{"go-monolith-example", "go", `D:\programmierung\go-samples\go-monolith-example`, "a990187"},
	{"golang-gin-realworld-example-app", "go", `D:\programmierung\go-samples\golang-gin-realworld-example-app`, "626c372"},
	{"wild-workouts-go-ddd-example", "go", `D:\programmierung\go-samples\wild-workouts-go-ddd-example`, "8ecfcdf"},
	{"wtf", "go", `D:\programmierung\go-samples\wtf`, "05bc90c"},
	{"go-rest-api", "go", `D:\programmierung\go-samples\go-rest-api`, "c310133"},
}
