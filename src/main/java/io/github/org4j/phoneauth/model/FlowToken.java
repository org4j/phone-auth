package io.github.org4j.phoneauth.model;

import java.time.Instant;

public record FlowToken(String token, Instant expiresAt, boolean hasUser) {

  @Override
  public String toString() {
    return "FlowToken[expiresAt=" + expiresAt + ", hasUser=" + hasUser + "]";
  }
}
