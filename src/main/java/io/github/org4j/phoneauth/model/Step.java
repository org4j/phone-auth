package io.github.org4j.phoneauth.model;

import java.time.Instant;

/** A right code's step token: single use, for its flow, number and key only. */
public record Step(String token, Instant expiresAt, boolean hasAccount) {

  @Override
  public String toString() {
    return "Step[expiresAt=" + expiresAt + ", hasAccount=" + hasAccount + "]";
  }
}
