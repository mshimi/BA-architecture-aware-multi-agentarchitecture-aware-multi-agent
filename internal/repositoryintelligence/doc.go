// Package repositoryintelligence contains the Repository Intelligence service.
//
// It analyzes a project, stores the knowledge and answers questions about
// it. The public API speaks only in repository concepts: modules, methods,
// endpoints, traces, tests, dependencies, violations.
//
// Files of this folder:
//
//	api.go, models.go, query_models.go  the public API and its types
//	errors.go                           the errors of the API
//	engine.go                           New and the list of analyzers
//	initialize.go, fileschanged.go, synchronize.go, status.go
//	                                    the lifecycle, one method per file
//	modules.go, violations.go, methods.go, endpoints.go, trace.go, tests.go
//	                                    the questions, one method per file
//	prepare.go, scope.go, budget.go     helpers of the questions: checks,
//	                                    the filter scope, the size budget
//
// Folders:
//
//	taskcontext  builds the TaskContext for an agent from the API (public)
//	internal/    the analyzers for each language and framework (java/,
//	             golang/) and their contract (model/). Go's internal rule
//	             keeps them out of reach for code outside this folder.
package repositoryintelligence
