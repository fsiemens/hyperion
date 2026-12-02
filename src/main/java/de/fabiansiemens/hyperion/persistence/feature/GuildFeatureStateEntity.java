package de.fabiansiemens.hyperion.persistence.feature;

import java.io.Serializable;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.IdClass;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Per-server override of a feature: enabled or disabled on this server. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "guild_feature_state")
@IdClass(GuildFeatureStateEntity.Key.class)
public class GuildFeatureStateEntity {

	@Id
	private long guildId;

	@Id
	@Column(length = 64)
	private String featureId;

	private boolean enabled;

	@Column(nullable = false)
	private Instant updatedAt;

	private Long updatedBy;

	@Data
	@NoArgsConstructor
	@AllArgsConstructor
	public static class Key implements Serializable {
		private static final long serialVersionUID = 1L;
		private long guildId;
		private String featureId;
	}
}
