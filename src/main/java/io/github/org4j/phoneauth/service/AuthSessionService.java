package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.SessionDto;
import java.util.Optional;
import java.util.UUID;

public interface AuthSessionService {

  Optional<SessionDto> findOpen(UUID id);

  Optional<SessionDto> findOpen(UUID userId, String key);

  Optional<SessionDto> findOpenByKey(String key);

  boolean end(UUID userId, UUID deviceId);

  void endAll(UUID userId);

  boolean raiseLevel(UUID id, int level);
}
