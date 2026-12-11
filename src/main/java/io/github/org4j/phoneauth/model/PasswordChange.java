package io.github.org4j.phoneauth.model;

import java.util.UUID;

public record PasswordChange(
    UUID accountId,
    String key,
    String stepToken,
    String currentPassword,
    String newPassword,
    boolean endOtherSessions,
    UUID requestId) {

  @Override
  public String toString() {
    return "PasswordChange[endOtherSessions=" + endOtherSessions + "]";
  }
}
