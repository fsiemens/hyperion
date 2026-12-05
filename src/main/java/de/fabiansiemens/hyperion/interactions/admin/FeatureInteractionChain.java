package de.fabiansiemens.hyperion.interactions.admin;

import java.util.List;

import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationContext;

import de.fabiansiemens.hyperion.core.annotations.InteractionCallback;
import de.fabiansiemens.hyperion.core.annotations.InteractionChain;
import de.fabiansiemens.hyperion.core.exceptions.InteractionErrorHandler;
import de.fabiansiemens.hyperion.core.exceptions.UiParseException;
import de.fabiansiemens.hyperion.core.feature.FeatureAccessService;
import de.fabiansiemens.hyperion.core.feature.FeatureDefinition;
import de.fabiansiemens.hyperion.core.feature.FeatureMode;
import de.fabiansiemens.hyperion.core.feature.FeatureRegistry;
import de.fabiansiemens.hyperion.core.locale.HyperionMessageSource;
import de.fabiansiemens.hyperion.core.resources.ResourceValidationService;
import de.fabiansiemens.hyperion.core.util.Arguments;
import de.fabiansiemens.hyperion.interactions.InteractionChainBase;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.components.container.Container;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.ButtonInteractionEvent;
import net.dv8tion.jda.api.events.interaction.component.StringSelectInteractionEvent;
import net.dv8tion.jda.api.interactions.callbacks.IReplyCallback;

/**
 * Ephemeral panel to switch features. Server part: members with "Manage Server" or bot admins.
 * Global part and language reload: bot admins only. Belongs to core (always active).
 */
@Slf4j
@InteractionChain
public class FeatureInteractionChain extends InteractionChainBase {

	private static final String PANEL_PATH = "admin/FeaturePanel.xml";
	/** Leaves room for the surrounding text within Discord's 2000 characters. */
	private static final int PROBLEM_TEXT_BUDGET = 1500;

	private final FeatureRegistry registry;
	private final FeatureAccessService access;
	private final HyperionMessageSource messageSource;
	private final InteractionErrorHandler errorHandler;
	private final ResourceValidationService resourceValidation;

	public FeatureInteractionChain(ApplicationContext context) {
		super(context);
		this.registry = context.getBean(FeatureRegistry.class);
		this.access = context.getBean(FeatureAccessService.class);
		this.messageSource = context.getBean(HyperionMessageSource.class);
		this.errorHandler = context.getBean(InteractionErrorHandler.class);
		this.resourceValidation = context.getBean(ResourceValidationService.class);
	}

	public void onFeatureCommand(SlashCommandInteractionEvent event) throws UiParseException {
		if(!mayOpen(event))
			return;
		event.replyComponents(buildPanel(event.getGuild(), event.getUser().getIdLong(), event.getMember(), null))
			.useComponentsV2().setEphemeral(true).queue();
	}

	@InteractionCallback(id = "ss.feature.select")
	public void onFeatureSelect(StringSelectInteractionEvent event, Arguments args) throws UiParseException {
		if(!mayOpen(event))
			return;
		String selected = event.getValues().getFirst();
		event.editComponents(buildPanel(event.getGuild(), event.getUser().getIdLong(), event.getMember(), selected))
			.useComponentsV2().queue();
	}

	@InteractionCallback(id = "b.feature.guild")
	public void onGuildSwitch(ButtonInteractionEvent event, Arguments args) throws UiParseException {
		long userId = event.getUser().getIdLong();
		if(event.getGuild() == null || !access.canManageGuild(userId, event.getMember())) {
			errorHandler.reply(event, "error.feature.unauthorized");
			return;
		}
		String feature = args.get("feature").asString();
		Boolean enabled = switch(String.valueOf(args.get("state").asString())) {
			case "on" -> Boolean.TRUE;
			case "off" -> Boolean.FALSE;
			default -> null;
		};
		registry.setGuildOverride(feature, event.getGuild().getIdLong(), enabled, userId);
		event.editComponents(buildPanel(event.getGuild(), userId, event.getMember(), feature)).useComponentsV2().queue();
	}

	@InteractionCallback(id = "b.feature.global")
	public void onGlobalSwitch(ButtonInteractionEvent event, Arguments args) throws UiParseException {
		long userId = event.getUser().getIdLong();
		if(!access.isGlobalAdmin(userId)) {
			errorHandler.reply(event, "error.feature.global-only");
			return;
		}
		String feature = args.get("feature").asString();
		FeatureMode mode = FeatureMode.valueOf(args.get("mode").asString());
		registry.setGlobalMode(feature, mode, userId);
		event.editComponents(buildPanel(event.getGuild(), userId, event.getMember(), feature)).useComponentsV2().queue();
	}

	@InteractionCallback(id = "b.feature.reload")
	public void onReload(ButtonInteractionEvent event, Arguments args) {
		if(!access.isGlobalAdmin(event.getUser().getIdLong())) {
			errorHandler.reply(event, "error.feature.global-only");
			return;
		}
		messageSource.purgeCache();
		log.info("Language cache purged by {}", event.getUser().getIdLong());

		ResourceValidationService.Report report = resourceValidation.validateAndLog();
		Guild guild = event.getGuild();
		String check = report.isClean()
				? les.getLocalizedExpression(".feature.reload.check-ok", guild, Arguments.of("files", report.fileCount()))
				: les.getLocalizedExpression(".feature.reload.check-problems", guild, Arguments.of("files", report.fileCount())
						.put("count", report.problems().size())
						.put("problems", problemText(report.problems())));
		event.reply(les.getLocalizedExpression("success.feature.reload", guild) + "\n" + check).setEphemeral(true).queue();
	}

	/** Problem lines that fit into the message; the full list is in the log. */
	private static String problemText(List<String> problems) {
		StringBuilder sb = new StringBuilder();
		int shown = 0;
		for(String problem : problems) {
			// never let file contents be resolved as locale expressions or end the code block
			String line = problem.replace("@{", "@\u200B{").replace("```", "` ` `");
			if(sb.length() + line.length() + 1 > PROBLEM_TEXT_BUDGET)
				break;
			sb.append(line).append('\n');
			shown++;
		}
		if(shown < problems.size())
			sb.append("\u2026 +").append(problems.size() - shown);
		return sb.toString().strip();
	}

	// ===== Rendering =====

	private boolean mayOpen(IReplyCallback event) {
		if(access.canManageGuild(event.getUser().getIdLong(), event.getMember()))
			return true;
		errorHandler.reply(event, "error.feature.unauthorized");
		return false;
	}

	private Container buildPanel(@Nullable Guild guild, long userId, @Nullable Member member, @Nullable String selected) throws UiParseException {
		Long guildId = guild == null ? null : guild.getIdLong();
		List<FeatureDefinition> features = registry.definitions();

		StringBuilder list = new StringBuilder();
		Arguments[] options = new Arguments[features.size()];
		for(int i = 0; i < features.size(); i++) {
			String id = features.get(i).id();
			if(i > 0)
				list.append("\n");
			list.append(statusIcon(id, guildId)).append(" **").append(name(id)).append("** – ")
				.append(modeText(id));
			if(guildId != null)
				list.append(" · @{.feature.panel.server}@: ").append(guildText(id, guildId));
			options[i] = Arguments.of("id", id).put("name", name(id)).put("summary", modeText(id));
		}

		Arguments args = Arguments.of("featureList", list.toString())
				.put("features", options)
				.put("hasSelection", selected != null)
				.put("inGuild", guildId != null)
				.put("isGlobalAdmin", access.isGlobalAdmin(userId))
				.put("canManageGuild", access.canManageGuild(userId, member))
				.put("feature", selected == null ? "" : selected)
				.put("selectedName", selected == null ? "" : name(selected))
				.put("selectedDetails", selected == null ? "" : details(selected, guildId))
				.put("globalMode", selected == null ? "" : registry.globalMode(selected).name())
				.put("guildState", selected == null || guildId == null ? "" : guildState(selected, guildId));
		return uiProvider.panelOf(PANEL_PATH, guild, args);
	}

	private String details(String id, @Nullable Long guildId) {
		StringBuilder sb = new StringBuilder("> @{.feature.panel.global}@: ").append(modeText(id));
		if(guildId != null)
			sb.append("\n> @{.feature.panel.server}@: ").append(guildText(id, guildId));
		sb.append("\n> @{.feature.panel.effective}@: ").append(registry.isActive(id, guildId) ? "@{.feature.active}@" : "@{.feature.inactive}@");
		return sb.toString();
	}

	private String statusIcon(String id, @Nullable Long guildId) {
		return registry.isActive(id, guildId) ? "🟢" : "🔴";
	}

	private String name(String id) {
		return "@{.feature.name." + id + "}@";
	}

	private String modeText(String id) {
		return "@{.feature.mode." + registry.globalMode(id).name().toLowerCase().replace('_', '-') + "}@";
	}

	private String guildState(String id, long guildId) {
		return registry.guildOverride(id, guildId).map(on -> on ? "on" : "off").orElse("default");
	}

	private String guildText(String id, long guildId) {
		return "@{.feature.guild." + guildState(id, guildId) + "}@";
	}
}
