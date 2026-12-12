package io.github.org4j.phoneauth.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import java.time.Instant;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class DeviceChallenge extends Inserted<String> {

  @Id private String challengeHash;
  private String keyThumbprint;
  private Instant expiresAt;

  public DeviceChallenge(String challengeHash, String keyThumbprint, Instant expiresAt) {
    this.challengeHash = challengeHash;
    this.keyThumbprint = keyThumbprint;
    this.expiresAt = expiresAt;
  }

  @Override
  public String getId() {
    return challengeHash;
  }
}
