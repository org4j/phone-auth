package io.github.org4j.phoneauth.model;

import java.time.Instant;

public record Step(String token, Instant expiresAt, boolean hasAccount) {

  @Override
  public String toString() {
    return "Step[expiresAt=" + expiresAt + ", hasAccount=" + hasAccount + "]";
  }
}
