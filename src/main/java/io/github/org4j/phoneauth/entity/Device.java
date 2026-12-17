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
public class Device extends Inserted<UUID> {

  @Id private UUID id;
  private UUID userId;
  private String keyThumbprint;
  private Instant createdAt;

  public Device(UUID id, UUID userId, String keyThumbprint) {
    this.id = id;
    this.userId = userId;
    this.keyThumbprint = keyThumbprint;
    this.createdAt = Instant.now();
  }
}
