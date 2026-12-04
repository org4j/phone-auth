package io.github.org4j.phoneauth.model;

import java.util.UUID;

/** A signed-in phone closes its account, with a code and the password. */
public record Deletion(
    UUID accountId, String key, String stepToken, String password, UUID requestId) {

  @Override
  public String toString() {
    return "Deletion[]";
  }
}
