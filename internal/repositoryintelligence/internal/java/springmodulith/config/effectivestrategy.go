package config

// EffectiveStrategy is the strategy that is really applied. A custom
// strategy is a Java class we cannot run, so the default is used instead.
func (p Project) EffectiveStrategy() string {
	if p.DetectionStrategy == StrategyExplicitlyAnnotated {
		return StrategyExplicitlyAnnotated
	}
	return StrategyDirectSubPackages
}
