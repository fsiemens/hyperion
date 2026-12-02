package de.fabiansiemens.hyperion.persistence.feature;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FeatureStateRepository extends JpaRepository<FeatureStateEntity, String> {
}
