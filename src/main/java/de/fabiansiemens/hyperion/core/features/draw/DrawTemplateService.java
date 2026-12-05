package de.fabiansiemens.hyperion.core.features.draw;

import java.io.IOException;
import java.io.InputStream;
import java.util.regex.Pattern;

import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import de.fabiansiemens.hyperion.core.exceptions.DrawException;
import de.fabiansiemens.hyperion.core.locale.LocalizedExpressionService;
import de.fabiansiemens.hyperion.core.resources.ResourceResolver;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.entities.Guild;

/**
 * Loads global draw templates. Templates are read on every use, so override files
 * on the server take effect without a restart.
 */
@Slf4j
@Service
public class DrawTemplateService {

	private static final String TEMPLATE_PATH = "draw/templates/%s.json";
	private static final Pattern TEMPLATE_ID = Pattern.compile("[a-z0-9-]{1,64}");

	private final ResourceResolver resolver;
	private final LocalizedExpressionService les;
	private final ObjectMapper mapper = new ObjectMapper()
			.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

	public DrawTemplateService(ResourceResolver resolver, LocalizedExpressionService les) {
		this.resolver = resolver;
		this.les = les;
	}

	/**
	 * Loads a template and resolves its locale expressions for the given guild.
	 * @throws DrawException if the template does not exist or cannot be read
	 */
	public DrawTemplate load(String templateId, @Nullable Guild guild) {
		if(templateId == null || !TEMPLATE_ID.matcher(templateId).matches())
			throw new DrawException("error.draw.template-not-found");

		Resource resource = resolver.resolve(TEMPLATE_PATH.formatted(templateId));
		if(!resource.exists())
			throw new DrawException("error.draw.template-not-found");

		DrawTemplate raw;
		try(InputStream in = resource.getInputStream()) {
			raw = mapper.readValue(in, DrawTemplate.class);
		} catch(IOException e) {
			log.warn("Could not read draw template '{}'", templateId, e);
			throw new DrawException("error.draw.template-invalid");
		}
		return localize(raw, guild);
	}

	private DrawTemplate localize(DrawTemplate template, @Nullable Guild guild) {
		return new DrawTemplate(
				text(template.title(), guild),
				text(template.description(), guild),
				template.maxParticipants(),
				localize(template.defaultPrize(), guild),
				template.prizesOrEmpty().stream().map(prize -> localize(prize, guild)).toList());
	}

	private DrawTemplate.Prize localize(DrawTemplate.@Nullable Prize prize, @Nullable Guild guild) {
		if(prize == null)
			return null;
		return new DrawTemplate.Prize(text(prize.name(), guild), prize.count(), text(prize.message(), guild));
	}

	private @Nullable String text(@Nullable String value, @Nullable Guild guild) {
		return value == null ? null : les.replacePlaceholders(value, guild);
	}
}
