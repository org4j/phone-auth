package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class ConsentRepository {

  private final String schema;
  private final JdbcClient jdbc;

  public ConsentRepository(String schema, DataSource dataSource) {
    this.schema = schema;
    this.jdbc = JdbcClient.create(dataSource);
  }

  public void insert(UUID accountId, String kind, String version, String deviceId, String address) {
    jdbc.sql(PhoneAuthConstants.CONSENT_INSERT.formatted(schema))
        .param("id", UUID.randomUUID())
        .param("account", accountId)
        .param("kind", kind)
        .param("version", version)
        .param("device", deviceId)
        .param("address", address)
        .param("now", Timestamp.from(Instant.now()))
        .update();
  }
}
