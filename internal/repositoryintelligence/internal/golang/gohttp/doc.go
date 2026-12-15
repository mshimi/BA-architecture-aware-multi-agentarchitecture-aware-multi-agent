// Package gohttp is the analyzer for Go backends: it finds the API (HTTP
// routes, gRPC and JSON-RPC methods), traces its functions and links its
// tests. Code answers the code questions of the model; gomodules builds on
// it. The work is done in the folders below:
//
//	endpoints  HTTP routes (net/http, Gin, Echo, chi, gorilla), gRPC,
//	           grpc-gateway and JSON-RPC
//	trace      follows a function to its callers and callees
//	testlinks  which tests reach a function, by calls or requests
//	fixtures   helpers for the tests
package gohttp
