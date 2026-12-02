package de.fabiansiemens.hyperion.core.feature;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Registration of a feature. Declared as a Spring bean; the {@link FeatureRegistry} collects all of them.
 *
 * @param id           unique id, also used in {@link Feature} and in the locale key {@code .feature.name.<id>}
 * @param defaultMode  mode while no global state is stored
 * @param dependencies features that must be active as well
 * @param healthCheck  reports whether the feature is currently usable (e.g. external service reachable)
 */
public record FeatureDefinition(String id, FeatureMode defaultMode, List<String> dependencies, BooleanSupplier healthCheck) {

	public FeatureDefinition {
		dependencies = List.copyOf(dependencies);
	}

	public static FeatureDefinition of(String id, FeatureMode defaultMode, String... dependencies) {
		return new FeatureDefinition(id, defaultMode, List.of(dependencies), () -> true);
	}
}
