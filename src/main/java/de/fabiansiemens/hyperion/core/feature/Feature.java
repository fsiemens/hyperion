package de.fabiansiemens.hyperion.core.feature;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Inherited;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Assigns a command, subcommand, interaction chain or listener to a feature.
 * Classes without this annotation belong to {@link FeatureRegistry#CORE} and are always active.
 */
@Documented
@Inherited
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.TYPE)
public @interface Feature {
	/** Feature id as declared by a {@link FeatureDefinition} bean. */
	String value();
}
