package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class DeviceKeyRepository {

  private final String schema;
  private final JdbcClient jdbc;

  public DeviceKeyRepository(String schema, DataSource dataSource) {
    this.schema = schema;
    this.jdbc = JdbcClient.create(dataSource);
  }

  public Optional<String> findPublicKeyByPhoneId(UUID phoneId) {
    return jdbc.sql(PhoneAuthConstants.DEVICE_KEY_FIND.formatted(schema))
        .param("phone", phoneId)
        .query(String.class)
        .optional();
  }

  // 0 when the phone already has a key.
  public int insert(UUID phoneId, String publicKey, String attestation) {
    return jdbc.sql(PhoneAuthConstants.DEVICE_KEY_INSERT.formatted(schema))
        .param("phone", phoneId)
        .param("key", publicKey)
        .param("attestation", attestation)
        .param("now", Timestamp.from(Instant.now()))
        .update();
  }
}
