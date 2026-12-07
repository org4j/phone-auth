package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** The accounts, phones, consents and sessions, in the app's schema. */
public final class Store {

  public record Account(
      UUID id, String phoneNumberHash, String passwordHash, String language, int highestLevel) {}

  public record Session(UUID id, UUID accountId, UUID phoneId, String key, int level) {}

  private final String schema;
  private final JdbcClient jdbc;
  private final TransactionTemplate transaction;

  public Store(
      String schema, DataSource dataSource, PlatformTransactionManager transactionManager) {
    this.schema = schema;
    this.jdbc = JdbcClient.create(dataSource);
    this.transaction = new TransactionTemplate(transactionManager);
  }

  public boolean hasAccount(String phoneNumberHash) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_OPEN_EXISTS))
        .param("hash", phoneNumberHash)
        .query(Boolean.class)
        .single();
  }

  public Optional<Account> account(String phoneNumberHash) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_OPEN_BY_HASH))
        .param("hash", phoneNumberHash)
        .query(Account.class)
        .optional();
  }

  public List<UUID> accountIds(String phoneNumberHash) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_IDS_BY_HASH))
        .param("hash", phoneNumberHash)
        .query((row, n) -> row.getObject("id", UUID.class))
        .list();
  }

  public Optional<Account> account(UUID id) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_OPEN_BY_ID))
        .param("id", id)
        .query(Account.class)
        .optional();
  }

  public void open(
      Account account,
      String key,
      String deviceId,
      String consentKind,
      String consentVersion,
      String address) {
    transaction.executeWithoutResult(
        status -> {
          Timestamp now = now();
          jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_INSERT))
              .param("id", account.id())
              .param("hash", account.phoneNumberHash())
              .param("password", account.passwordHash())
              .param("language", account.language())
              .param("level", account.highestLevel())
              .param("now", now)
              .update();
          addPhone(account.id(), key, deviceId, now);
          jdbc.sql(sql(PhoneAuthConstants.CONSENT_INSERT))
              .param("id", UUID.randomUUID())
              .param("account", account.id())
              .param("kind", consentKind)
              .param("version", consentVersion)
              .param("device", deviceId)
              .param("address", address)
              .param("now", now)
              .update();
        });
  }

  /** Ends the phone's open session, of any account, and opens this one's at its level. */
  public Session signIn(Account account, String key, String deviceId, int level) {
    return transaction.execute(
        status -> {
          Timestamp now = now();
          UUID phone =
              jdbc.sql(sql(PhoneAuthConstants.PHONE_FIND))
                  .param("account", account.id())
                  .param("key", key)
                  .query(UUID.class)
                  .optional()
                  .orElseGet(() -> addPhone(account.id(), key, deviceId, now));
          jdbc.sql(sql(PhoneAuthConstants.SESSION_END_ON_PHONE))
              .param("key", key)
              .param("now", now)
              .update();
          Session session = new Session(UUID.randomUUID(), account.id(), phone, key, level);
          jdbc.sql(sql(PhoneAuthConstants.SESSION_INSERT))
              .param("id", session.id())
              .param("account", account.id())
              .param("phone", phone)
              .param("key", key)
              .param("level", level)
              .param("now", now)
              .update();
          jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_RAISE))
              .param("id", account.id())
              .param("level", level)
              .update();
          return session;
        });
  }

  public Optional<Session> openSession(UUID id) {
    return jdbc.sql(sql(PhoneAuthConstants.SESSION_OPEN_BY_ID))
        .param("id", id)
        .query(Session.class)
        .optional();
  }

  public Optional<Session> openSession(UUID accountId, String key) {
    return jdbc.sql(sql(PhoneAuthConstants.SESSION_OPEN_ON_KEY))
        .param("account", accountId)
        .param("key", key)
        .query(Session.class)
        .optional();
  }

  public void endSession(UUID accountId, String key) {
    jdbc.sql(sql(PhoneAuthConstants.SESSION_END))
        .param("account", accountId)
        .param("key", key)
        .param("now", now())
        .update();
  }

  public void changePassword(UUID accountId, String passwordHash, String key, boolean endOthers) {
    transaction.executeWithoutResult(
        status -> {
          setPassword(accountId, passwordHash);
          if (endOthers) {
            jdbc.sql(sql(PhoneAuthConstants.SESSION_END_OTHERS))
                .param("account", accountId)
                .param("key", key)
                .param("now", now())
                .update();
          }
        });
  }

  public void setLanguage(UUID accountId, String language) {
    jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_LANGUAGE))
        .param("id", accountId)
        .param("language", language)
        .update();
  }

  /** Closes the account and ends its sessions: its number is free for a new sign-up. */
  public void close(UUID accountId) {
    transaction.executeWithoutResult(
        status -> {
          Timestamp now = now();
          jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_CLOSE))
              .param("id", accountId)
              .param("now", now)
              .update();
          jdbc.sql(sql(PhoneAuthConstants.SESSION_END_ALL))
              .param("account", accountId)
              .param("now", now)
              .update();
        });
  }

  public void setPassword(UUID accountId, String passwordHash) {
    jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_PASSWORD))
        .param("id", accountId)
        .param("password", passwordHash)
        .update();
  }

  private UUID addPhone(UUID accountId, String key, String deviceId, Timestamp now) {
    UUID id = UUID.randomUUID();
    jdbc.sql(sql(PhoneAuthConstants.PHONE_INSERT))
        .param("id", id)
        .param("account", accountId)
        .param("key", key)
        .param("device", deviceId)
        .param("now", now)
        .update();
    return id;
  }

  private String sql(String template) {
    return template.formatted(schema);
  }

  private static Timestamp now() {
    return Timestamp.from(Instant.now());
  }
}
