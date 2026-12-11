package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class SessionRepository {

  public record Row(UUID id, UUID accountId, UUID phoneId, String key, int level) {}

  private final String schema;
  private final JdbcClient jdbc;

  public SessionRepository(String schema, DataSource dataSource) {
    this.schema = schema;
    this.jdbc = JdbcClient.create(dataSource);
  }

  public Optional<Row> findOpenById(UUID id) {
    return jdbc.sql(sql(PhoneAuthConstants.SESSION_OPEN_BY_ID))
        .param("id", id)
        .query(Row.class)
        .optional();
  }

  public Optional<Row> findOpenByAccountIdAndKeyThumbprint(UUID accountId, String key) {
    return jdbc.sql(sql(PhoneAuthConstants.SESSION_OPEN_ON_KEY))
        .param("account", accountId)
        .param("key", key)
        .query(Row.class)
        .optional();
  }

  public Optional<Row> findOpenByKeyThumbprint(String key) {
    return jdbc.sql(sql(PhoneAuthConstants.SESSION_OPEN_BY_KEY))
        .param("key", key)
        .query(Row.class)
        .optional();
  }

  public void insert(Row session) {
    jdbc.sql(sql(PhoneAuthConstants.SESSION_INSERT))
        .param("id", session.id())
        .param("account", session.accountId())
        .param("phone", session.phoneId())
        .param("key", session.key())
        .param("level", session.level())
        .param("now", now())
        .update();
  }

  // Raises only, and only an open session; the session's account when it rose.
  public Optional<UUID> updateLevelById(UUID id, int level) {
    return jdbc.sql(sql(PhoneAuthConstants.SESSION_RAISE))
        .param("id", id)
        .param("level", level)
        .query(UUID.class)
        .optional();
  }

  // Of any account: a phone has one open session.
  public void updateEndedAtByKeyThumbprint(String key) {
    jdbc.sql(sql(PhoneAuthConstants.SESSION_END_ON_PHONE))
        .param("key", key)
        .param("now", now())
        .update();
  }

  public void updateEndedAtByAccountIdAndKeyThumbprint(UUID accountId, String key) {
    jdbc.sql(sql(PhoneAuthConstants.SESSION_END))
        .param("account", accountId)
        .param("key", key)
        .param("now", now())
        .update();
  }

  public void updateEndedAtByAccountIdExceptKeyThumbprint(UUID accountId, String key) {
    jdbc.sql(sql(PhoneAuthConstants.SESSION_END_OTHERS))
        .param("account", accountId)
        .param("key", key)
        .param("now", now())
        .update();
  }

  public boolean updateEndedAtByAccountIdAndPhoneId(UUID accountId, UUID phoneId) {
    return jdbc.sql(sql(PhoneAuthConstants.SESSION_END_BY_PHONE_ID))
            .param("account", accountId)
            .param("phone", phoneId)
            .param("now", now())
            .update()
        > 0;
  }

  /** The phones whose sessions it ended. */
  public List<UUID> updateEndedAtByAccountId(UUID accountId) {
    return jdbc
        .sql(sql(PhoneAuthConstants.SESSION_END_ALL + " RETURNING phone_id"))
        .param("account", accountId)
        .param("now", now())
        .query(UUID.class)
        .list()
        .stream()
        .map(Objects::requireNonNull)
        .toList();
  }

  private String sql(String template) {
    return template.formatted(schema);
  }

  private static Timestamp now() {
    return Timestamp.from(Instant.now());
  }
}
