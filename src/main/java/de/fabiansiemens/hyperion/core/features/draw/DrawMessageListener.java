package de.fabiansiemens.hyperion.core.features.draw;

import java.util.List;

import org.springframework.stereotype.Component;

import de.fabiansiemens.hyperion.core.annotations.JdaListener;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.events.message.MessageBulkDeleteEvent;
import net.dv8tion.jda.api.events.message.MessageDeleteEvent;
import net.dv8tion.jda.api.hooks.SubscribeEvent;

/**
 * Deletes a draw when its public panel message is deleted in Discord
 * (by a moderator, or by the bot itself after the owner deleted the draw).
 * Runs independently of the feature state, so no orphaned draws remain.
 */
@Slf4j
@Component
@JdaListener
public class DrawMessageListener {

	private final DrawService drawService;

	public DrawMessageListener(DrawService drawService) {
		this.drawService = drawService;
	}

	@SubscribeEvent
	public void onMessageDelete(MessageDeleteEvent event) {
		if(!event.isFromGuild())
			return;
		deleteDraws(List.of(event.getMessageIdLong()));
	}

	@SubscribeEvent
	public void onMessageBulkDelete(MessageBulkDeleteEvent event) {
		deleteDraws(event.getMessageIds().stream().map(Long::parseUnsignedLong).toList());
	}

	private void deleteDraws(List<Long> messageIds) {
		try {
			drawService.deleteByMessages(messageIds);
		} catch(RuntimeException e) {
			log.warn("Could not delete draws of deleted messages {}", messageIds, e);
		}
	}
}
