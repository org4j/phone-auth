package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.phoneauth.enums.Closure;
import io.github.org4j.phoneauth.event.AccountClosed;
import io.github.org4j.phoneauth.model.Account;
import io.github.org4j.phoneauth.repository.AccountRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.service.AuthAccountService;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

public final class AuthAccountServiceImpl implements AuthAccountService {

  private final AccountRepository accounts;
  private final SessionRepository sessions;
  private final TransactionTemplate transaction;
  private final ApplicationEventPublisher events;

  public AuthAccountServiceImpl(
      AccountRepository accounts,
      SessionRepository sessions,
      TransactionTemplate transaction,
      ApplicationEventPublisher events) {
    this.accounts = accounts;
    this.sessions = sessions;
    this.transaction = transaction;
    this.events = events;
  }

  @Override
  public Optional<Account> findOpen(UUID accountId) {
    return accounts
        .findOpenById(accountId)
        .map(
            account ->
                new Account(
                    account.id(),
                    Locale.forLanguageTag(account.language()),
                    account.highestLevel()));
  }

  @Override
  public boolean close(UUID accountId, Closure closure) {
    boolean closed =
        Boolean.TRUE.equals(
            transaction.execute(
                status -> {
                  if (!accounts.updateClosedAtById(accountId)) {
                    return false;
                  }
                  sessions.updateEndedAtByAccountId(accountId);
                  return true;
                }));
    if (closed) {
      events.publishEvent(new AccountClosed(accountId, closure));
    }
    return closed;
  }
}
