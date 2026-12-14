package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.enums.Closure;
import io.github.org4j.phoneauth.model.AccountDto;
import java.util.Optional;
import java.util.UUID;

public interface AuthAccountService {

  Optional<AccountDto> findOpen(UUID accountId);

  boolean close(UUID accountId, Closure closure);

  void raiseLevel(UUID accountId, int level);
}
