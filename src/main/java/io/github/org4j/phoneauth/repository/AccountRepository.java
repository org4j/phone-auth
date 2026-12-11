package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class AccountRepository {

  public record Row(
      UUID id, String phoneNumberHash, String passwordHash, String language, int highestLevel) {}

  private final String schema;
  private final JdbcClient jdbc;

  public AccountRepository(String schema, DataSource dataSource) {
    this.schema = schema;
    this.jdbc = JdbcClient.create(dataSource);
  }

  public boolean existsOpenByPhoneNumberHash(String phoneNumberHash) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_OPEN_EXISTS))
        .param("hash", phoneNumberHash)
        .query(Boolean.class)
        .single();
  }

  public Optional<Row> findOpenByPhoneNumberHash(String phoneNumberHash) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_OPEN_BY_HASH))
        .param("hash", phoneNumberHash)
        .query(Row.class)
        .optional();
  }

  public List<UUID> findIdsByPhoneNumberHash(String phoneNumberHash) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_IDS_BY_HASH))
        .param("hash", phoneNumberHash)
        .query((row, n) -> row.getObject("id", UUID.class))
        .list();
  }

  public Optional<Row> findOpenById(UUID id) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_OPEN_BY_ID))
        .param("id", id)
        .query(Row.class)
        .optional();
  }

  public void insert(Row account) {
    jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_INSERT))
        .param("id", account.id())
        .param("hash", account.phoneNumberHash())
        .param("password", account.passwordHash())
        .param("language", account.language())
        .param("level", account.highestLevel())
        .param("now", now())
        .update();
  }

  public void updatePasswordHashById(UUID id, String passwordHash) {
    jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_PASSWORD))
        .param("id", id)
        .param("password", passwordHash)
        .update();
  }

  public void updateLanguageById(UUID id, String language) {
    jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_LANGUAGE))
        .param("id", id)
        .param("language", language)
        .update();
  }

  // Raises only: a lower level leaves the highest one as it is.
  public void updateHighestLevelById(UUID id, int level) {
    jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_RAISE)).param("id", id).param("level", level).update();
  }

  public boolean updateClosedAtById(UUID id) {
    return jdbc.sql(sql(PhoneAuthConstants.ACCOUNT_CLOSE))
            .param("id", id)
            .param("now", now())
            .update()
        > 0;
  }

  private String sql(String template) {
    return template.formatted(schema);
  }

  private static Timestamp now() {
    return Timestamp.from(Instant.now());
  }
}
