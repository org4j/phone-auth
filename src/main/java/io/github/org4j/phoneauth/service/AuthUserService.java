package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.enums.ClosureReason;
import io.github.org4j.phoneauth.model.UserDto;
import java.util.Optional;
import java.util.UUID;

public interface AuthUserService {

  Optional<UserDto> findOpen(UUID userId);

  boolean close(UUID userId, ClosureReason reason);

  void raiseLevel(UUID userId, int level);
}
