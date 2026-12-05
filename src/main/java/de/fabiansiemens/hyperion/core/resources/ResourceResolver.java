package de.fabiansiemens.hyperion.core.resources;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.SortedSet;
import java.util.TreeSet;
import java.util.stream.Stream;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

/**
 * Resolves resource files (commands, UI definitions, locales) by a logical path such as
 * {@code ui/panels/draw/DrawPanel.xml}.
 * <p>
 * A file below the override root (default: working directory) takes precedence; otherwise the
 * file packaged in the JAR (classpath) is used. Overrides apply per file.
 */
@Slf4j
@Service
public class ResourceResolver {

	/** Folders below the override root that are reported at startup. */
	private static final List<String> OVERRIDABLE_FOLDERS = List.of("commands", "ui", "locale");

	private final Path overrideRoot;

	public ResourceResolver(@Value("${resources.override-root:.}") String overrideRoot) {
		this.overrideRoot = Path.of(overrideRoot).toAbsolutePath().normalize();
	}

	/**
	 * @return the override file if present, otherwise the classpath resource (which may not exist)
	 */
	public Resource resolve(String logicalPath) {
		return resolveOverride(logicalPath).orElseGet(() -> resolveClasspath(logicalPath));
	}

	/** Only the file from the override root, if present. */
	public Optional<Resource> resolveOverride(String logicalPath) {
		Path file = overrideRoot.resolve(normalize(logicalPath)).normalize();
		if(!file.startsWith(overrideRoot) || !Files.isRegularFile(file))
			return Optional.empty();
		return Optional.of(new FileSystemResource(file));
	}

	/** Only the resource packaged in the JAR. */
	public Resource resolveClasspath(String logicalPath) {
		return new ClassPathResource(normalize(logicalPath));
	}

	/**
	 * Lists all files below a folder, from the JAR and the override root combined.
	 * @param folder logical folder, e.g. {@code ui}
	 * @param suffix file name suffix, e.g. {@code .xml}
	 * @return sorted logical paths, e.g. {@code ui/panels/draw/DrawPanel.xml}
	 */
	public SortedSet<String> listFiles(String folder, String suffix) {
		String base = normalize(folder);
		if(!base.endsWith("/"))
			base += "/";
		SortedSet<String> paths = new TreeSet<>();

		PathMatchingResourcePatternResolver patternResolver = new PathMatchingResourcePatternResolver(getClass().getClassLoader());
		try {
			String rootUrl = patternResolver.getResource("classpath:" + base).getURL().toString();
			for(Resource resource : patternResolver.getResources("classpath*:" + base + "**/*" + suffix)) {
				String url = resource.getURL().toString();
				if(url.startsWith(rootUrl))
					paths.add(base + url.substring(rootUrl.length()));
			}
		} catch(IOException e) {
			log.debug("Could not list packaged resources in {}", base, e);
		}

		Path dir = overrideRoot.resolve(base);
		if(Files.isDirectory(dir)) {
			try(Stream<Path> files = Files.walk(dir)) {
				files.filter(Files::isRegularFile)
					.filter(file -> file.getFileName().toString().endsWith(suffix))
					.forEach(file -> paths.add(normalize(overrideRoot.relativize(file).toString())));
			} catch(IOException e) {
				log.warn("Could not list resource overrides in {}", dir, e);
			}
		}
		return paths;
	}

	/** Strips leading "./" and "/" so that logical paths work for both lookups. */
	public static String normalize(String logicalPath) {
		String path = logicalPath.replace('\\', '/');
		while(path.startsWith("./") || path.startsWith("/"))
			path = path.startsWith("./") ? path.substring(2) : path.substring(1);
		return path;
	}

	@PostConstruct
	void logOverrides() {
		log.info("Resource override root: {}", overrideRoot);
		for(String folder : OVERRIDABLE_FOLDERS) {
			Path dir = overrideRoot.resolve(folder);
			if(!Files.isDirectory(dir))
				continue;
			try(Stream<Path> files = Files.walk(dir)) {
				List<Path> overrides = files.filter(Files::isRegularFile).toList();
				if(overrides.isEmpty())
					continue;
				log.info("{} file(s) in '{}' override the packaged resources", overrides.size(), folder);
				overrides.forEach(file -> log.debug("Override: {}", overrideRoot.relativize(file)));
			} catch(IOException e) {
				log.warn("Could not list resource overrides in {}", dir, e);
			}
		}
	}
}
