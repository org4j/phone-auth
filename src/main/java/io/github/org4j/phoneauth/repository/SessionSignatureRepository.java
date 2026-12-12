package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class SessionSignatureRepository {

  private final String schema;
  private final JdbcClient jdbc;

  public SessionSignatureRepository(String schema, DataSource dataSource) {
    this.schema = schema;
    this.jdbc = JdbcClient.create(dataSource);
  }

  public void upsert(UUID sessionId) {
    jdbc.sql(PhoneAuthConstants.SIGNATURE_UPSERT.formatted(schema))
        .param("session", sessionId)
        .param("now", Timestamp.from(Instant.now()))
        .update();
  }

  public Optional<Instant> findSignedAtBySessionId(UUID sessionId) {
    return jdbc.sql(PhoneAuthConstants.SIGNATURE_FIND.formatted(schema))
        .param("session", sessionId)
        .query(Timestamp.class)
        .optional()
        .map(Timestamp::toInstant);
  }
}
