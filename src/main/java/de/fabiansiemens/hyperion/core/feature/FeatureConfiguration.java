package de.fabiansiemens.hyperion.core.feature;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Features of the current code base. Existing features default to {@link FeatureMode#ENABLED};
 * new features should start with {@link FeatureMode#DISABLED}.
 * Once the modules are split up (phase 2), each module declares its own definition.
 */
@Configuration
public class FeatureConfiguration {

	@Bean FeatureDefinition rollFeature()       { return FeatureDefinition.of("roll", FeatureMode.ENABLED); }
	@Bean FeatureDefinition bankFeature()       { return FeatureDefinition.of("bank", FeatureMode.ENABLED); }
	@Bean FeatureDefinition audioFeature()      { return FeatureDefinition.of("audio", FeatureMode.ENABLED); }
	@Bean FeatureDefinition aiFeature()         { return FeatureDefinition.of("ai", FeatureMode.ENABLED); }
	@Bean FeatureDefinition drawFeature()       { return FeatureDefinition.of("draw", FeatureMode.ENABLED); }
	@Bean FeatureDefinition calculateFeature()  { return FeatureDefinition.of("calculate", FeatureMode.ENABLED); }
	@Bean FeatureDefinition weatherFeature()    { return FeatureDefinition.of("weather", FeatureMode.ENABLED); }
	@Bean FeatureDefinition inventoryFeature()  { return FeatureDefinition.of("inventory", FeatureMode.ENABLED); }
	@Bean FeatureDefinition schedulingFeature() { return FeatureDefinition.of("scheduling", FeatureMode.ENABLED); }
	@Bean FeatureDefinition safeguardFeature()  { return FeatureDefinition.of("safeguard", FeatureMode.ENABLED); }
}
