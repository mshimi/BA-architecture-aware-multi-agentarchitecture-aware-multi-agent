// Package springboot is the analyzer for a Spring Boot project without
// application modules (a monolith), and Code, which answers the code
// questions (methods, endpoints, traces, tests) for every Spring Boot
// project. The springmodulith analyzer builds on Code.
//
// The work is done in the folders below:
//
//	detect       the application class and the build file
//	properties   application.properties and application.yml
//	expressions  constants and string concatenation in Java code
//	endpoints    controllers and their HTTP mappings
//	events       event listeners and publishers
//	trace        follows a method to its callers and callees
//	testlinks    which tests reach a method
package springboot
