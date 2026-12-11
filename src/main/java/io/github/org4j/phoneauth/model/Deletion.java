package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record Deletion(
    UUID accountId, String key, String stepToken, String password, UUID requestId) {

  @Override
  public String toString() {
    return "Deletion[]";
  }
}
