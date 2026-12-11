package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.event.LevelRaised;
import io.github.org4j.phoneauth.event.SessionEnded;
import io.github.org4j.phoneauth.model.Session;
import io.github.org4j.phoneauth.repository.AccountRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.service.AuthSessionService;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

public final class AuthSessionServiceImpl implements AuthSessionService {

  private final SessionRepository sessions;
  private final AccountRepository accounts;
  private final TransactionTemplate transaction;
  private final ApplicationEventPublisher events;

  public AuthSessionServiceImpl(
      SessionRepository sessions,
      AccountRepository accounts,
      TransactionTemplate transaction,
      ApplicationEventPublisher events) {
    this.sessions = sessions;
    this.accounts = accounts;
    this.transaction = transaction;
    this.events = events;
  }

  @Override
  public Optional<Session> findOpen(UUID id) {
    return sessions.findOpenById(id).map(AuthSessionServiceImpl::session);
  }

  @Override
  public Optional<Session> findOpen(UUID accountId, String key) {
    return sessions
        .findOpenByAccountIdAndKeyThumbprint(accountId, key)
        .map(AuthSessionServiceImpl::session);
  }

  @Override
  public Optional<Session> findOpenByKey(String key) {
    return sessions.findOpenByKeyThumbprint(key).map(AuthSessionServiceImpl::session);
  }

  @Override
  public boolean end(UUID accountId, UUID phoneId) {
    if (!sessions.updateEndedAtByAccountIdAndPhoneId(accountId, phoneId)) {
      return false;
    }
    events.publishEvent(new SessionEnded(accountId, phoneId));
    return true;
  }

  @Override
  public void endAll(UUID accountId) {
    sessions
        .updateEndedAtByAccountId(accountId)
        .forEach(phoneId -> events.publishEvent(new SessionEnded(accountId, phoneId)));
  }

  @Override
  public boolean raiseLevel(UUID id, int level) {
    Optional<UUID> accountId =
        Objects.requireNonNull(
            transaction.execute(
                status -> {
                  Optional<UUID> raised = sessions.updateLevelById(id, level);
                  raised.ifPresent(account -> accounts.updateHighestLevelById(account, level));
                  return raised;
                }));
    accountId.ifPresent(account -> events.publishEvent(new LevelRaised(account, id, level)));
    return accountId.isPresent();
  }

  private static Session session(SessionRepository.Row row) {
    return new Session(row.id(), row.accountId(), row.phoneId(), row.level());
  }
}
