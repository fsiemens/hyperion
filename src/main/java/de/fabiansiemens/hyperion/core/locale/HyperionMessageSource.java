package de.fabiansiemens.hyperion.core.locale;

import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.MessageFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.support.AbstractMessageSource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import de.fabiansiemens.hyperion.core.resources.ResourceResolver;
import lombok.extern.slf4j.Slf4j;

/**
 * Message source for the bot's language files ({@code locale/language*.properties}).
 * <p>
 * Lookup order per key: override file of the locale, packaged file of the locale, then the same for
 * the less specific locales down to the base file. Overrides therefore apply per key, and an override
 * of the base file never hides a packaged translation.
 * <p>
 * Loaded files are cached; the whole cache is purged after {@code locale.cache-ttl} (default 5 minutes),
 * so edited override files take effect without a restart.
 */
@Slf4j
@Component("messageSource")
public class HyperionMessageSource extends AbstractMessageSource {

	private final ResourceResolver resolver;
	private final String localePath;
	private final String baseName;
	private final Duration cacheTtl;

	private final Map<String, Properties> cache = new ConcurrentHashMap<>();
	private volatile long cacheCreatedAt = System.nanoTime();

	public HyperionMessageSource(
			ResourceResolver resolver,
			@Value("${locale.path:locale}") String localePath,
			@Value("${locale.base-name:language}") String baseName,
			@Value("${locale.cache-ttl:5m}") Duration cacheTtl) {
		this.resolver = resolver;
		this.localePath = localePath.endsWith("/") ? localePath : localePath + "/";
		this.baseName = baseName;
		this.cacheTtl = cacheTtl;
		setAlwaysUseMessageFormat(false);
		setUseCodeAsDefaultMessage(false);
	}

	@Override
	protected String resolveCodeWithoutArguments(String code, Locale locale) {
		purgeIfExpired();
		for(String fileName : fileNamesFor(locale)) {
			String value = load(fileName).getProperty(code);
			if(value != null)
				return value;
		}
		return null;
	}

	@Override
	protected MessageFormat resolveCode(String code, Locale locale) {
		String message = resolveCodeWithoutArguments(code, locale);
		return message == null ? null : createMessageFormat(message, locale);
	}

	/** Clears the cache immediately, e.g. after editing override files. */
	public void purgeCache() {
		cache.clear();
		cacheCreatedAt = System.nanoTime();
		log.debug("Locale cache purged");
	}

	private void purgeIfExpired() {
		if(System.nanoTime() - cacheCreatedAt > cacheTtl.toNanos())
			purgeCache();
	}

	/** language_de_DE, language_de, language (no fallback to the JVM default locale). */
	private List<String> fileNamesFor(Locale locale) {
		List<String> names = new ArrayList<>();
		if(locale != null && !locale.getLanguage().isEmpty()) {
			if(!locale.getCountry().isEmpty())
				names.add(baseName + "_" + locale.getLanguage() + "_" + locale.getCountry());
			names.add(baseName + "_" + locale.getLanguage());
		}
		names.add(baseName);
		return names;
	}

	/** Packaged file, overlaid by the override file of the same name. */
	private Properties load(String fileName) {
		return cache.computeIfAbsent(fileName, name -> {
			String logicalPath = localePath + name + ".properties";
			Properties merged = new Properties();
			read(resolver.resolveClasspath(logicalPath)).ifPresent(merged::putAll);
			read(resolver.resolveOverride(logicalPath).orElse(null)).ifPresent(merged::putAll);
			return merged;
		});
	}

	/** Reads UTF-8, falling back to ISO-8859-1 like {@link java.util.PropertyResourceBundle}. */
	private Optional<Properties> read(Resource resource) {
		if(resource == null || !resource.exists())
			return Optional.empty();
		try(InputStream in = resource.getInputStream()) {
			byte[] bytes = in.readAllBytes();
			String text;
			try {
				text = StandardCharsets.UTF_8.newDecoder()
						.onMalformedInput(CodingErrorAction.REPORT)
						.onUnmappableCharacter(CodingErrorAction.REPORT)
						.decode(ByteBuffer.wrap(bytes)).toString();
			} catch(CharacterCodingException e) {
				text = new String(bytes, StandardCharsets.ISO_8859_1);
			}
			Properties properties = new Properties();
			properties.load(new StringReader(text));
			return Optional.of(properties);
		} catch(IOException e) {
			log.warn("Could not read locale file {}", resource, e);
			return Optional.empty();
		}
	}
}
