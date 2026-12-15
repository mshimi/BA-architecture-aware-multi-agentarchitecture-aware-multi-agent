package naming

// How a reference was found.
const (
	ViaImport         = "import"          // import com.shop.Order;
	ViaFullName       = "full-name"       // com.shop.Order written in the code
	ViaSamePackage    = "same-package"    // Order used without import, same package
	ViaWildcardImport = "wildcard-import" // import com.shop.*; then Order
)
