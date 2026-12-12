package io.github.org4j.phoneauth.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Session extends Inserted<UUID> {

  @Id private UUID id;
  private UUID accountId;
  private UUID phoneId;
  private String keyThumbprint;

  @JdbcTypeCode(SqlTypes.SMALLINT)
  private int level;

  private Instant createdAt;
  private @Nullable Instant endedAt;

  public Session(UUID id, UUID accountId, UUID phoneId, String keyThumbprint, int level) {
    this.id = id;
    this.accountId = accountId;
    this.phoneId = phoneId;
    this.keyThumbprint = keyThumbprint;
    this.level = level;
    this.createdAt = Instant.now();
  }
}
