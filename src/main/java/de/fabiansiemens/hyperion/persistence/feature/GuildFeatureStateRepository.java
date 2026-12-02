package de.fabiansiemens.hyperion.persistence.feature;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface GuildFeatureStateRepository extends JpaRepository<GuildFeatureStateEntity, GuildFeatureStateEntity.Key> {
}
