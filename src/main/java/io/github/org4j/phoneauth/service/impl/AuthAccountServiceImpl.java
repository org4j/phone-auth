package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.enums.Closure;
import io.github.org4j.phoneauth.event.AccountClosed;
import io.github.org4j.phoneauth.mapper.PhoneAuthMapper;
import io.github.org4j.phoneauth.model.AccountDto;
import io.github.org4j.phoneauth.repository.AccountRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.service.AuthAccountService;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

@RequiredArgsConstructor
public final class AuthAccountServiceImpl implements AuthAccountService {

  private final AccountRepository accounts;
  private final SessionRepository sessions;
  private final TransactionTemplate transaction;
  private final ApplicationEventPublisher events;
  private final PhoneAuthMapper mapper;

  @Override
  public Optional<AccountDto> findOpen(UUID accountId) {
    return accounts.findByIdAndClosedAtIsNull(accountId).map(mapper::toAccountDto);
  }

  @Override
  public boolean close(UUID accountId, Closure closure) {
    boolean closed =
        Boolean.TRUE.equals(
            transaction.execute(
                status -> {
                  Instant now = Instant.now();
                  if (accounts.updateClosedAtById(accountId, now) == 0) {
                    return false;
                  }
                  sessions.updateEndedAtByAccountId(accountId, now);
                  return true;
                }));
    if (closed) {
      events.publishEvent(new AccountClosed(accountId, closure));
    }
    return closed;
  }

  @Override
  public void raiseLevel(UUID accountId, int level) {
    accounts.updateHighestLevelById(accountId, level);
  }
}
