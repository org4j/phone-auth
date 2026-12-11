package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.model.Session;
import java.util.Optional;
import java.util.UUID;

public interface AuthSessionService {

  Optional<Session> findOpen(UUID id);

  Optional<Session> findOpen(UUID accountId, String key);

  Optional<Session> findOpenByKey(String key);

  boolean end(UUID accountId, UUID phoneId);

  void endAll(UUID accountId);

  boolean raiseLevel(UUID id, int level);
}
