package de.fabiansiemens.hyperion.core.feature;

/** Global mode of a feature. */
public enum FeatureMode {
	/** Active everywhere, unless a server disables it. */
	ENABLED,
	/** Active nowhere. */
	DISABLED,
	/** Active only on servers that enable it. */
	OPT_IN
}
