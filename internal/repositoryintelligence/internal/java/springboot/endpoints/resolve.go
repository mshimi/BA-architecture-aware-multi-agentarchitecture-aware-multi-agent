package endpoints

import (
	"strconv"
	"strings"

	"multi_agent/internal/repositoryintelligence/internal/httppath"
	"multi_agent/internal/repositoryintelligence/internal/java/springboot/properties"
)

// Resolve replaces the placeholders in endpoint paths with the
// values of the application, as the running server would serve them, and
// keeps the written path as Pattern. The same handler method mapped twice
// to what is now one path (two placeholders with the same value, or "/x"
// and "/x/") is listed once.
func Resolve(endpoints []Endpoint, properties properties.Properties) []Endpoint {
	var result []Endpoint
	seen := map[string]bool{}
	for _, endpoint := range endpoints {
		if strings.Contains(endpoint.Path, "${") {
			endpoint.Pattern = endpoint.Path
			endpoint.Path = cleanPath(properties.Resolve(endpoint.Path))
		}
		key := endpoint.HTTPMethod + " " + endpoint.Path + " " + endpoint.Controller + "." + endpoint.Handler + "@" + strconv.Itoa(endpoint.StartLine)
		if seen[key] {
			continue
		}
		seen[key] = true
		result = append(result, endpoint)
	}
	return result
}

// cleanPath removes the empty segments a placeholder with an empty value
// leaves: "/" + "" + "/1/book" gives "/1/book".
func cleanPath(path string) string {
	segments := httppath.Segments(path)
	var kept []string
	for _, segment := range segments {
		if segment != "" {
			kept = append(kept, segment)
		}
	}
	cleaned := "/" + strings.Join(kept, "/")
	if strings.HasSuffix(path, "/") && cleaned != "/" {
		cleaned += "/"
	}
	return cleaned
}
