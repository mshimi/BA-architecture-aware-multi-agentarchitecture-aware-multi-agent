// Package httppath matches the URL of an HTTP request with the path of an
// endpoint. It is shared by every technology: Spring writes path variables
// as {id}, Gin and Echo as :id, and a value the analysis could not know is
// written {}.
package httppath
