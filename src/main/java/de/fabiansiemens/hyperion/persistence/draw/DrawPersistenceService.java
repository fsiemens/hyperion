package de.fabiansiemens.hyperion.persistence.draw;

import java.util.Collection;
import java.util.List;

import org.springframework.stereotype.Service;

import de.fabiansiemens.hyperion.persistence.CrudPersistenceService;

@Service
public class DrawPersistenceService extends CrudPersistenceService<DrawEntity, Long, DrawRepository> {

	public DrawPersistenceService(DrawRepository repos) {
		super(repos);
	}

	public List<DrawEntity> findByMessageIds(Collection<Long> messageIds) {
		if(messageIds.isEmpty())
			return List.of();
		return repository.findAllByMessageIdIn(messageIds);
	}
}
