package config

// The module detection strategies Spring Modulith offers through the
// spring.modulith.detection-strategy setting.
const (
	// StrategyDirectSubPackages: every direct subpackage of the base package
	// is a module. This is the default.
	StrategyDirectSubPackages = "direct-sub-packages"

	// StrategyExplicitlyAnnotated: only packages annotated with
	// @ApplicationModule (or jMolecules' @Module) are modules.
	StrategyExplicitlyAnnotated = "explicitly-annotated"
)

const Property = "spring.modulith.detection-strategy"
