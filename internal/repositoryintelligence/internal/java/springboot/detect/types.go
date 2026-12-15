package detect

import (
	"errors"

	"multi_agent/internal/repositoryintelligence/internal/java/build"
)

// ErrNoApplicationClass is returned when no @SpringBootApplication class exists.
var ErrNoApplicationClass = errors.New("springboot: no @SpringBootApplication class found")

// ErrSeveralApplicationClasses is returned when more than one exists. One
// application per project is supported.
var ErrSeveralApplicationClasses = errors.New("springboot: more than one @SpringBootApplication class found")

// Application describes a detected Spring Boot application.
type Application struct {
	Java build.Project // general information from the build files

	ApplicationClass string // e.g. "com.example.demo.DemoApplication"
	ApplicationFile  string // e.g. "src/main/java/com/example/demo/DemoApplication.java"

	// BasePackage is the package of the application class. Spring Boot scans
	// it and everything below it.
	BasePackage string

	SpringBootVersion string // empty if not declared in the project's own build file
}
