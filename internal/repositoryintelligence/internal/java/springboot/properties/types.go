package properties

// Properties are the settings of the application as the default profile
// sees them: application.properties and application.yml of the main
// resources.
type Properties struct {
	files []propertyFile
}

type propertyFile struct {
	text string
	yaml bool
}
