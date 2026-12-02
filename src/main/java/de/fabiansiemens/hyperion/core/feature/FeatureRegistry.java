package de.fabiansiemens.hyperion.core.feature;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.ClassUtils;

import de.fabiansiemens.hyperion.persistence.feature.FeatureStateEntity;
import de.fabiansiemens.hyperion.persistence.feature.FeatureStateRepository;
import de.fabiansiemens.hyperion.persistence.feature.GuildFeatureStateEntity;
import de.fabiansiemens.hyperion.persistence.feature.GuildFeatureStateRepository;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

/**
 * Knows all features and decides whether a feature is active for a server.
 * <p>
 * Resolution: {@link #CORE} is always active. Otherwise the global mode (stored or default) applies:
 * DISABLED → inactive; ENABLED → active unless the server disabled it; OPT_IN → active only if the
 * server enabled it. In DMs (no server) ENABLED counts as active, OPT_IN as inactive.
 * All dependencies must be active as well.
 * <p>
 * States are loaded once and kept in memory; changes go through this class and are written through.
 */
@Slf4j
@Service
public class FeatureRegistry {

	public static final String CORE = "core";

	private final Map<String, FeatureDefinition> definitions;
	private final FeatureStateRepository globalRepository;
	private final GuildFeatureStateRepository guildRepository;
	private final ApplicationContext context;

	private final Map<String, FeatureMode> globalStates = new ConcurrentHashMap<>();
	private final Map<GuildFeatureStateEntity.Key, Boolean> guildStates = new ConcurrentHashMap<>();

	public FeatureRegistry(List<FeatureDefinition> definitions,
			FeatureStateRepository globalRepository,
			GuildFeatureStateRepository guildRepository,
			ApplicationContext context) {
		Map<String, FeatureDefinition> map = new LinkedHashMap<>();
		definitions.stream()
			.sorted(Comparator.comparing(FeatureDefinition::id))
			.forEach(def -> {
				if(CORE.equals(def.id()) || map.put(def.id(), def) != null)
					throw new IllegalStateException("Invalid or duplicate feature id: " + def.id());
			});
		this.definitions = map;
		this.globalRepository = globalRepository;
		this.guildRepository = guildRepository;
		this.context = context;
	}

	@PostConstruct
	void loadStates() {
		globalRepository.findAll().forEach(state -> globalStates.put(state.getFeatureId(), state.getMode()));
		guildRepository.findAll().forEach(state -> guildStates.put(new GuildFeatureStateEntity.Key(state.getGuildId(), state.getFeatureId()), state.isEnabled()));
		log.info("Registered {} features: {} ({} global, {} server states stored)",
				definitions.size(), definitions.keySet(), globalStates.size(), guildStates.size());
	}

	/** Reports @Feature annotations that reference unknown features. */
	@EventListener(ApplicationReadyEvent.class)
	void validateAssignments() {
		context.getBeansWithAnnotation(Feature.class).forEach((name, bean) -> {
			String id = featureOf(bean);
			if(!CORE.equals(id) && !definitions.containsKey(id))
				log.error("Bean '{}' is assigned to unknown feature '{}' – it will be treated as always active", name, id);
		});
	}

	// ===== Lookup =====

	public List<FeatureDefinition> definitions() {
		return List.copyOf(definitions.values());
	}

	public Optional<FeatureDefinition> definition(String featureId) {
		return Optional.ofNullable(definitions.get(featureId));
	}

	/** Feature id of a bean (via {@link Feature}, also on superclasses), {@link #CORE} if none. */
	public String featureOf(Object bean) {
		Feature feature = AnnotationUtils.findAnnotation(ClassUtils.getUserClass(bean), Feature.class);
		return feature == null ? CORE : feature.value();
	}

	public FeatureMode globalMode(String featureId) {
		FeatureMode stored = globalStates.get(featureId);
		if(stored != null)
			return stored;
		FeatureDefinition def = definitions.get(featureId);
		return def == null ? FeatureMode.ENABLED : def.defaultMode();
	}

	/** Server override: true = enabled, false = disabled, empty = follow global mode. */
	public Optional<Boolean> guildOverride(String featureId, long guildId) {
		return Optional.ofNullable(guildStates.get(new GuildFeatureStateEntity.Key(guildId, featureId)));
	}

	public boolean isActive(String featureId, @Nullable Long guildId) {
		return isActive(featureId, guildId, new HashSet<>());
	}

	private boolean isActive(String featureId, @Nullable Long guildId, Set<String> visited) {
		if(CORE.equals(featureId))
			return true;
		FeatureDefinition def = definitions.get(featureId);
		if(def == null)
			return true;	// unknown ids are reported at startup
		if(!visited.add(featureId))
			return false;	// dependency cycle on the current path

		boolean active = switch(globalMode(featureId)) {
			case DISABLED -> false;
			case ENABLED -> guildId == null || guildOverride(featureId, guildId).orElse(true);
			case OPT_IN -> guildId != null && guildOverride(featureId, guildId).orElse(false);
		};

		boolean result = active && def.dependencies().stream().allMatch(dep -> isActive(dep, guildId, visited))
				&& def.healthCheck().getAsBoolean();
		visited.remove(featureId);	// only the current path counts as a cycle
		return result;
	}

	// ===== Changes =====

	public void setGlobalMode(String featureId, FeatureMode mode, long actorId) {
		requireKnown(featureId);
		FeatureStateEntity state = globalRepository.findById(featureId).orElseGet(FeatureStateEntity::new);
		state.setFeatureId(featureId);
		state.setMode(mode);
		state.setUpdatedAt(Instant.now());
		state.setUpdatedBy(actorId);
		globalRepository.save(state);
		globalStates.put(featureId, mode);
		log.info("Feature '{}' globally set to {} by {}", featureId, mode, actorId);
	}

	/** @param enabled true/false, or null to remove the override */
	public void setGuildOverride(String featureId, long guildId, @Nullable Boolean enabled, long actorId) {
		requireKnown(featureId);
		GuildFeatureStateEntity.Key key = new GuildFeatureStateEntity.Key(guildId, featureId);
		if(enabled == null) {
			guildRepository.deleteById(key);
			guildStates.remove(key);
		} else {
			GuildFeatureStateEntity state = guildRepository.findById(key).orElseGet(GuildFeatureStateEntity::new);
			state.setGuildId(guildId);
			state.setFeatureId(featureId);
			state.setEnabled(enabled);
			state.setUpdatedAt(Instant.now());
			state.setUpdatedBy(actorId);
			guildRepository.save(state);
			guildStates.put(key, enabled);
		}
		log.info("Feature '{}' on server {} set to {} by {}", featureId, guildId, enabled == null ? "default" : enabled, actorId);
	}

	private void requireKnown(String featureId) {
		if(!definitions.containsKey(featureId))
			throw new IllegalArgumentException("Unknown feature: " + featureId);
	}
}
