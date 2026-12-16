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
public class Consent extends Inserted<UUID> {

  @Id private UUID id;
  private UUID accountId;
  private String kind;
  private String textVersion;
  private String keyThumbprint;
  private String networkAddress;
  private Instant createdAt;

  public Consent(
      UUID id,
      UUID accountId,
      String kind,
      String textVersion,
      String keyThumbprint,
      String networkAddress) {
    this.id = id;
    this.accountId = accountId;
    this.kind = kind;
    this.textVersion = textVersion;
    this.keyThumbprint = keyThumbprint;
    this.networkAddress = networkAddress;
    this.createdAt = Instant.now();
  }
}
