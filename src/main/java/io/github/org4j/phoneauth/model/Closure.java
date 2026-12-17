package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record Closure(UUID userId, String key, String flowToken, String password, UUID requestId) {

  @Override
  public String toString() {
    return "Closure[]";
  }
}
