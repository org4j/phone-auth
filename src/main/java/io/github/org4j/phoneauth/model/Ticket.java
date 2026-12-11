package io.github.org4j.phoneauth.model;

import java.time.Instant;

public record Ticket(String value, Instant expiresAt, int level) {

  @Override
  public String toString() {
    return "Ticket[expiresAt=" + expiresAt + ", level=" + level + "]";
  }
}
