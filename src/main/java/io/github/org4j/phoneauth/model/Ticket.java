package io.github.org4j.phoneauth.model;

import java.time.Instant;

/** For the token server: works once, until it expires, with the key it was issued for. */
public record Ticket(String value, Instant expiresAt, int level) {

  @Override
  public String toString() {
    return "Ticket[expiresAt=" + expiresAt + ", level=" + level + "]";
  }
}
