package loader

import (
	"path"
	"strings"
)

// IsMock is true for a type that stands in for real code in tests or is
// never the real target of a call:
//
//   - declared in a test file;
//   - in a generated mock file (mockgen, mockery);
//   - named Mock... or ...Mock, or declared in a file mock*.go;
//   - in a package named mock or mocks, or ending in "test" like
//     observabilitytest: by Go convention (net/http/httptest) such packages
//     hold test helpers;
//   - a generated Unimplemented...Server of gRPC, which real servers embed
//     only as a default.
func IsMock(typ TypeDecl) bool {
	if typ.Test {
		return true
	}
	file := strings.ToLower(path.Base(typ.File))
	if typ.Generated && (strings.Contains(file, "mock") || strings.HasPrefix(typ.Name, "Mock") || strings.HasPrefix(typ.Name, "Unimplemented")) {
		return true
	}
	// Hand-written mocks: TrainerServiceMock, MockStore, or a type in
	// mock.go / mocks.go / mock_store.go.
	if strings.HasPrefix(typ.Name, "Mock") || strings.HasSuffix(typ.Name, "Mock") || strings.HasPrefix(file, "mock") {
		return true
	}
	return typ.Helper || IsTestHelperPackage(typ.Package)
}
