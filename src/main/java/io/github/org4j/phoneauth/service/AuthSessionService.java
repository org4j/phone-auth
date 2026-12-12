package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.SessionDto;
import java.util.Optional;
import java.util.UUID;

public interface AuthSessionService {

  Optional<SessionDto> findOpen(UUID id);

  Optional<SessionDto> findOpen(UUID accountId, String key);

  Optional<SessionDto> findOpenByKey(String key);

  boolean end(UUID accountId, UUID phoneId);

  void endAll(UUID accountId);

  boolean raiseLevel(UUID id, int level);
}
