package io.github.org4j.phoneauth.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Phone extends Inserted<UUID> {

  @Id private UUID id;
  private UUID accountId;
  private String keyThumbprint;
  private Instant createdAt;

  public Phone(UUID id, UUID accountId, String keyThumbprint) {
    this.id = id;
    this.accountId = accountId;
    this.keyThumbprint = keyThumbprint;
    this.createdAt = Instant.now();
  }
}
