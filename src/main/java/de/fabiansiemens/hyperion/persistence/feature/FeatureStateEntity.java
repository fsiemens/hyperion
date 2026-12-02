package de.fabiansiemens.hyperion.persistence.feature;

import java.time.Instant;

import de.fabiansiemens.hyperion.core.feature.FeatureMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Stored global mode of a feature. */
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "feature_state")
public class FeatureStateEntity {

	@Id
	@Column(length = 64)
	private String featureId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private FeatureMode mode;

	@Column(nullable = false)
	private Instant updatedAt;

	private Long updatedBy;
}
