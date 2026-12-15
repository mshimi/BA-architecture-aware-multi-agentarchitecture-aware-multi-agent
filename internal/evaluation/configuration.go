package evaluation

import "strings"

// configurationTouched lists the changed files that configure the
// application or its build: evidence when a test error looks like the
// infrastructure (a broken datasource setting gives "Connection refused"
// too).
func configurationTouched(changed []string) []string {
	var touched []string
	for _, file := range changed {
		switch {
		case strings.HasPrefix(file, "src/main/resources/"),
			file == "pom.xml", file == "build.gradle", file == "build.gradle.kts", file == "go.mod":
			touched = append(touched, file)
		}
	}
	return touched
}
