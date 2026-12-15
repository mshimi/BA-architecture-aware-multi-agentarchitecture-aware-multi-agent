package benchmark

import "strings"

// infrastructureSignatures are the texts in a test's failure that point to
// Docker, Testcontainers or the database rather than to the team's change.
// A signature is evidence for the adjudication of a run, never a verdict: a
// change that breaks the datasource configuration produces "Connection
// refused" too. The list is extended only between series, never during one.
var infrastructureSignatures = []string{
	"ContainerLaunchException",
	"Could not find a valid Docker environment",
	"DockerClientException",
	"ContainerFetchException",
	"Timed out waiting for container",
	"Previous attempts to find a Docker environment failed",
	"Connection refused",
}

// InfrastructureSignature returns the first signature found in a failure's
// text, or "" when there is none.
func InfrastructureSignature(text string) string {
	for _, signature := range infrastructureSignatures {
		if strings.Contains(text, signature) {
			return signature
		}
	}
	return ""
}
