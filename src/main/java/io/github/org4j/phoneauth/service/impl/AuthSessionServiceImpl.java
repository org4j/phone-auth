package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.event.LevelRaised;
import io.github.org4j.phoneauth.event.SessionEnded;
import io.github.org4j.phoneauth.mapper.PhoneAuthMapper;
import io.github.org4j.phoneauth.model.Session;
import io.github.org4j.phoneauth.repository.AccountRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.service.AuthSessionService;
import java.time.Instant;
import java.util.List;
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
    return sessions.findOpenById(id).map(PhoneAuthMapper::session);
  }

  @Override
  public Optional<Session> findOpen(UUID accountId, String key) {
    return sessions
        .findOpenByAccountIdAndKeyThumbprint(accountId, key)
        .map(PhoneAuthMapper::session);
  }

  @Override
  public Optional<Session> findOpenByKey(String key) {
    return sessions.findOpenByKeyThumbprint(key).map(PhoneAuthMapper::session);
  }

  @Override
  public boolean end(UUID accountId, UUID phoneId) {
    if (sessions.updateEndedAtByAccountIdAndPhoneId(accountId, phoneId, Instant.now()) == 0) {
      return false;
    }
    events.publishEvent(new SessionEnded(accountId, phoneId));
    return true;
  }

  @Override
  public void endAll(UUID accountId) {
    List<Session> ended =
        Objects.requireNonNull(
            transaction.execute(
                status -> {
                  List<Session> open =
                      sessions.findByAccountIdAndEndedAtIsNull(accountId).stream()
                          .map(PhoneAuthMapper::session)
                          .toList();
                  sessions.updateEndedAtByIdIn(
                      open.stream().map(Session::id).toList(), Instant.now());
                  return open;
                }));
    ended.forEach(session -> events.publishEvent(new SessionEnded(accountId, session.phoneId())));
  }

  @Override
  public boolean raiseLevel(UUID id, int level) {
    Optional<UUID> accountId =
        Objects.requireNonNull(
            transaction.execute(
                status -> {
                  if (sessions.updateLevelById(id, level) == 0) {
                    return Optional.<UUID>empty();
                  }
                  UUID account = sessions.findAccountIdById(id).orElseThrow();
                  accounts.updateHighestLevelById(account, level);
                  return Optional.of(account);
                }));
    accountId.ifPresent(account -> events.publishEvent(new LevelRaised(account, id, level)));
    return accountId.isPresent();
  }
}
