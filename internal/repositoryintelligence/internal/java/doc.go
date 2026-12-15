// Package java groups everything the Repository Intelligence knows about
// Java projects. This folder has no code of its own; it only holds this map.
//
// The Java language:
//
//	build       the project layout from pom.xml / build.gradle
//	sources     parses every .java file of a project
//	parser      source text -> syntax.File
//	syntax      the parsed model: File, Type, Method, Field, Call, ...
//	lexical     pure text helpers
//	naming      resolves a written type name to its qualified name
//	references  which project type uses which other project type
//	callgraph   resolves calls to the methods they reach
//
// The frameworks, built on the language folders:
//
//	springboot      a Spring Boot application: endpoints, traces, tests
//	springmodulith  Spring Modulith modules, dependencies and rules
//
// Imports go one way: springmodulith -> springboot -> the language
// folders. The language folders never import a framework folder.
package java
