package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record PasswordChange(
    UUID userId,
    String key,
    String flowToken,
    String currentPassword,
    String newPassword,
    boolean endOtherSessions,
    UUID requestId) {

  @Override
  public String toString() {
    return "PasswordChange[endOtherSessions=" + endOtherSessions + "]";
  }
}
