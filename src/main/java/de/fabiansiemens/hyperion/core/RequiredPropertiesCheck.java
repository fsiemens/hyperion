package de.fabiansiemens.hyperion.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;

/**
 * Aborts the start with a clear message if required secrets are missing.
 * The secrets files are imported as optional, so without this check a missing file
 * only shows up later as an unrelated error (e.g. "Failed to determine a suitable driver class").
 * Registered in {@code HyperionApplication.main}, runs before the context is created.
 */
public class RequiredPropertiesCheck implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

	static final List<String> REQUIRED_PROPERTIES = List.of(
			"spring.datasource.url",
			"jda.token");

	@Override
	public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
		ConfigurableEnvironment env = event.getEnvironment();
		List<String> missing = REQUIRED_PROPERTIES.stream()
				.filter(key -> {
					String value = env.getProperty(key);
					return value == null || value.isBlank();
				})
				.toList();

		if(!missing.isEmpty())
			throw new IllegalStateException(message(missing, env.getActiveProfiles()));
	}

	static String message(List<String> missing, String[] activeProfiles) {
		Path workDir = Path.of("").toAbsolutePath();
		StringBuilder sb = new StringBuilder();
		sb.append("Required properties are missing: ").append(String.join(", ", missing)).append('.');
		sb.append(" They are expected in a secrets file. Working directory: ").append(workDir).append('.');
		sb.append(" Looked for (any of):");
		for(Path candidate : candidates(activeProfiles))
			sb.append("\n  ").append(workDir.resolve(candidate)).append(Files.isRegularFile(candidate) ? "  [found]" : "  [not found]");
		return sb.toString();
	}

	/**
	 * Mirrors the optional imports: application.properties (always loaded) imports secrets.properties,
	 * application-&lt;profile&gt;.properties imports secrets-&lt;profile&gt;.properties.
	 */
	static List<Path> candidates(String[] activeProfiles) {
		Set<String> names = new LinkedHashSet<>();
		for(String profile : activeProfiles)
			names.add("secrets-" + profile + ".properties");
		names.add("secrets.properties");

		List<Path> paths = new ArrayList<>();
		for(String name : names) {
			paths.add(Path.of("config", name));
			paths.add(Path.of(name));
		}
		return paths;
	}
}
