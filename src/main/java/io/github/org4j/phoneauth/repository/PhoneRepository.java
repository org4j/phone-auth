package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.model.Phone;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class PhoneRepository {

  private final String schema;
  private final JdbcClient jdbc;

  public PhoneRepository(String schema, DataSource dataSource) {
    this.schema = schema;
    this.jdbc = JdbcClient.create(dataSource);
  }

  public Optional<UUID> findIdByAccountIdAndKeyThumbprint(UUID accountId, String key) {
    return jdbc.sql(sql(PhoneAuthConstants.PHONE_FIND))
        .param("account", accountId)
        .param("key", key)
        .query(UUID.class)
        .optional();
  }

  public Optional<Phone> findByIdAndAccountId(UUID id, UUID accountId) {
    return jdbc.sql(sql(PhoneAuthConstants.PHONE_BY_ID))
        .param("id", id)
        .param("account", accountId)
        .query(Phone.class)
        .optional();
  }

  public UUID insert(UUID accountId, String key, String deviceId) {
    UUID id = UUID.randomUUID();
    jdbc.sql(sql(PhoneAuthConstants.PHONE_INSERT))
        .param("id", id)
        .param("account", accountId)
        .param("key", key)
        .param("device", deviceId)
        .param("now", Timestamp.from(Instant.now()))
        .update();
    return id;
  }

  private String sql(String template) {
    return template.formatted(schema);
  }
}
