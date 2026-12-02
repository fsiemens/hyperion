package de.fabiansiemens.hyperion.core.feature;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.Permission;
import net.dv8tion.jda.api.entities.Member;

/**
 * Who may switch features: bot admins (Discord IDs in {@code hyperion.admin-ids}) globally and on every
 * server, members with "Manage Server" on their own server.
 */
@Slf4j
@Service
public class FeatureAccessService {

	private final Set<Long> adminIds;

	public FeatureAccessService(@Value("${hyperion.admin-ids:}") String adminIds) {
		this.adminIds = Arrays.stream(adminIds.split(","))
				.map(String::strip)
				.filter(s -> !s.isEmpty())
				.map(Long::parseLong)
				.collect(Collectors.toUnmodifiableSet());
		if(this.adminIds.isEmpty())
			log.warn("No bot admins configured (hyperion.admin-ids) – global feature switches are unavailable");
	}

	public boolean isGlobalAdmin(long userId) {
		return adminIds.contains(userId);
	}

	public boolean canManageGuild(long userId, @Nullable Member member) {
		return isGlobalAdmin(userId) || (member != null && member.hasPermission(Permission.MANAGE_SERVER));
	}
}
