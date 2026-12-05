package de.fabiansiemens.hyperion.core.resources;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import de.fabiansiemens.hyperion.core.commands.CommandImportService;
import de.fabiansiemens.hyperion.core.ui.UiImportService;
import lombok.extern.slf4j.Slf4j;

/**
 * Checks all resource files (UI definitions, commands, embeds, language files) and reports
 * every problem in one place. Problems are only logged, the bot keeps running.
 * Runs at startup and when a bot admin reloads the language files.
 */
@Slf4j
@Service
public class ResourceValidationService {

	/** Locale expression in UI files and language values, e.g. @{.draw.panel.title}@ */
	private static final Pattern LOCALE_REFERENCE = Pattern.compile("@\\{([^{}@\\s]+)\\}@");

	private final ResourceResolver resolver;
	private final UiImportService uiImportService;
	private final CommandImportService commandImportService;
	private final String commandsRoot;
	private final String embedsRoot;
	private final String localePath;
	private final String localeBaseName;

	public ResourceValidationService(ResourceResolver resolver,
			UiImportService uiImportService,
			CommandImportService commandImportService,
			@Value("${commands.root}") String commandsRoot,
			@Value("${ui.embeds.root}") String embedsRoot,
			@Value("${locale.path:locale}") String localePath,
			@Value("${locale.base-name:language}") String localeBaseName) {
		this.resolver = resolver;
		this.uiImportService = uiImportService;
		this.commandImportService = commandImportService;
		this.commandsRoot = ResourceResolver.normalize(commandsRoot);
		this.embedsRoot = ResourceResolver.normalize(embedsRoot);
		this.localePath = ResourceResolver.normalize(localePath);
		this.localeBaseName = localeBaseName;
	}

	/**
	 * @param problems one line per problem, prefixed with the logical file path
	 * @param fileCount number of checked files
	 */
	public record Report(List<String> problems, int fileCount) {
		public boolean isClean() {
			return problems.isEmpty();
		}
	}

	/** Runs before the bot connects to Discord, so problems show up early in the log. */
	@Order(Ordered.HIGHEST_PRECEDENCE)
	@EventListener(ApplicationReadyEvent.class)
	public void validateOnStartup() {
		validateAndLog();
	}

	/** Runs all checks and logs the result. Never throws. */
	public Report validateAndLog() {
		Report report;
		try {
			report = validate();
		} catch(RuntimeException e) {
			log.warn("Resource check failed", e);
			return new Report(List.of("resource check failed: " + e.getMessage()), 0);
		}

		if(report.isClean()) {
			log.info("Resource check: {} files, no problems", report.fileCount());
		} else {
			log.warn("Resource check: {} files, {} problem(s):", report.fileCount(), report.problems().size());
			report.problems().forEach(problem -> log.warn("  {}", problem));
		}
		return report;
	}

	public Report validate() {
		List<String> problems = new ArrayList<>();
		Map<String, Set<String>> references = new LinkedHashMap<>();
		int files = 0;

		// UI definitions
		for(String path : resolver.listFiles("ui", ".xml")) {
			files++;
			String schema = uiImportService.schemaFor(path);
			if(schema == null) {
				problems.add(path + ": no schema known for this folder");
				continue;
			}
			uiImportService.validate(path, schema).forEach(problem -> problems.add(path + ":" + problem));
			collectReferences(path, read(path, problems), references);
		}

		// Commands
		for(String path : resolver.listFiles(commandsRoot, ".json")) {
			files++;
			try {
				commandImportService.importCommand(path.substring(commandsRoot.length()));
			} catch(Exception e) {
				problems.add(path + ": " + message(e));
			}
		}

		// Embeds
		for(String path : resolver.listFiles(embedsRoot, ".json")) {
			files++;
			try {
				uiImportService.parseEmbedJson(path.substring(embedsRoot.length()));
			} catch(Exception e) {
				problems.add(path + ": " + message(e));
			}
		}

		files += validateLocales(references, problems);
		return new Report(List.copyOf(problems), files);
	}

	/**
	 * Checks that referenced keys exist in the root language file and that every
	 * translation file has the same keys as the root file.
	 * @return number of checked language files
	 */
	private int validateLocales(Map<String, Set<String>> uiReferences, List<String> problems) {
		String root = localePath + "/" + localeBaseName + ".properties";
		Map<String, Properties> languages = new LinkedHashMap<>();
		for(String path : resolver.listFiles(localePath, ".properties")) {
			String name = path.substring(path.lastIndexOf('/') + 1);
			if(name.equals(localeBaseName + ".properties") || name.startsWith(localeBaseName + "_"))
				languages.put(path, load(path, problems));
		}

		Properties rootKeys = languages.get(root);
		if(rootKeys == null) {
			problems.add(root + ": root language file not found");
			return languages.size();
		}

		// References in language values point to other keys
		Map<String, Set<String>> references = new LinkedHashMap<>(uiReferences);
		languages.forEach((path, properties) ->
			properties.stringPropertyNames().forEach(key -> collectReferences(path, properties.getProperty(key), references)));

		references.forEach((path, keys) -> {
			Set<String> missing = new TreeSet<>();
			for(String key : keys)
				if(!rootKeys.containsKey(key))
					missing.add(key);
			if(!missing.isEmpty())
				problems.add(path + ": unknown locale key(s): " + String.join(", ", missing));
		});

		languages.forEach((path, properties) -> {
			if(path.equals(root))
				return;
			Set<String> missing = new TreeSet<>(rootKeys.stringPropertyNames());
			missing.removeAll(properties.stringPropertyNames());
			if(!missing.isEmpty())
				problems.add(path + ": " + missing.size() + " key(s) not translated (root text is used): " + String.join(", ", missing));

			Set<String> extra = new TreeSet<>(properties.stringPropertyNames());
			extra.removeAll(rootKeys.stringPropertyNames());
			if(!extra.isEmpty())
				problems.add(path + ": " + extra.size() + " key(s) missing in the root file: " + String.join(", ", extra));
		});
		return languages.size();
	}

	private void collectReferences(String path, String text, Map<String, Set<String>> references) {
		if(text == null)
			return;
		Matcher matcher = LOCALE_REFERENCE.matcher(text);
		while(matcher.find())
			references.computeIfAbsent(path, p -> new TreeSet<>()).add(matcher.group(1));
	}

	private String read(String path, List<String> problems) {
		Resource resource = resolver.resolve(path);
		try(InputStream in = resource.getInputStream()) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch(IOException e) {
			problems.add(path + ": " + message(e));
			return null;
		}
	}

	/**
	 * Packaged file overlaid by the override file, per key, like the message source does.
	 * Language files are ISO-8859-1 with \\u escapes, as read by {@link Properties#load(InputStream)}.
	 */
	private Properties load(String path, List<String> problems) {
		Properties properties = new Properties();
		Resource packaged = resolver.resolveClasspath(path);
		if(packaged.exists())
			loadInto(properties, packaged, path, problems);
		resolver.resolveOverride(path).ifPresent(override -> loadInto(properties, override, path + " (override)", problems));
		return properties;
	}

	private void loadInto(Properties properties, Resource resource, String name, List<String> problems) {
		try(InputStream in = resource.getInputStream()) {
			properties.load(in);
		} catch(IOException | IllegalArgumentException e) {
			problems.add(name + ": " + message(e));
		}
	}

	private static String message(Throwable e) {
		Throwable cause = e;
		while(cause.getCause() != null && cause.getCause() != cause)
			cause = cause.getCause();
		return cause == e ? String.valueOf(e.getMessage()) : e.getMessage() + " (" + cause.getMessage() + ")";
	}
}
