package de.fabiansiemens.hyperion.commands.admin;

import java.io.IOException;

import org.springframework.context.ApplicationContext;

import de.fabiansiemens.hyperion.core.annotations.Command;
import de.fabiansiemens.hyperion.core.commands.slash.SlashCommandBase;
import de.fabiansiemens.hyperion.core.exceptions.UiParseException;
import de.fabiansiemens.hyperion.interactions.admin.FeatureInteractionChain;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;

/** /feature – switch features globally (bot admins) or per server (server admins). Part of core. */
@Command(dataFile = "admin/Feature.json")
public class FeatureCommand extends SlashCommandBase {

	public FeatureCommand(ApplicationContext context) throws IOException, IllegalArgumentException {
		super(FeatureCommand.class, context);
	}

	@Override
	public void performSlashCommand(SlashCommandInteractionEvent event) throws UiParseException {
		context.getBean(FeatureInteractionChain.class).onFeatureCommand(event);
	}
}
