package de.fabiansiemens.hyperion.core.features.draw;

import java.util.List;

import org.jspecify.annotations.Nullable;

/**
 * Predefined draw configuration, loaded from {@code draw/templates/<id>.json}.
 * Texts may contain locale expressions ({@code @{key}@}); they are resolved
 * when the template is applied, so the draw holds plain texts afterwards.
 *
 * @param title optional name of the draw
 * @param description optional description of the draw
 * @param maxParticipants null = unlimited
 * @param defaultPrize null = localized default role without message
 */
public record DrawTemplate(
		@Nullable String title,
		@Nullable String description,
		@Nullable Integer maxParticipants,
		@Nullable Prize defaultPrize,
		@Nullable List<Prize> prizes) {

	public record Prize(String name, int count, @Nullable String message) { }

	public List<Prize> prizesOrEmpty() {
		return prizes == null ? List.of() : prizes;
	}
}
