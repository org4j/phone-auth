package io.github.org4j.phoneauth.repository;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.sql.Timestamp;
import java.time.Instant;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

public final class DeviceChallengeRepository {

  private final String schema;
  private final JdbcClient jdbc;

  public DeviceChallengeRepository(String schema, DataSource dataSource) {
    this.schema = schema;
    this.jdbc = JdbcClient.create(dataSource);
  }

  public void insert(String challengeHash, String key, Instant expiresAt) {
    jdbc.sql(PhoneAuthConstants.CHALLENGE_INSERT.formatted(schema))
        .param("hash", challengeHash)
        .param("key", key)
        .param("expires", Timestamp.from(expiresAt))
        .update();
  }

  public int deleteUnexpiredByChallengeHashAndKeyThumbprint(String challengeHash, String key) {
    return jdbc.sql(PhoneAuthConstants.CHALLENGE_SPEND.formatted(schema))
        .param("hash", challengeHash)
        .param("key", key)
        .param("now", Timestamp.from(Instant.now()))
        .update();
  }

  public void deleteExpired() {
    jdbc.sql(PhoneAuthConstants.CHALLENGE_PURGE.formatted(schema))
        .param("now", Timestamp.from(Instant.now()))
        .update();
  }
}
