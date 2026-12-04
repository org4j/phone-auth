package io.github.org4j.phoneauth.model;

import java.util.UUID;

/**
 * A signed-in phone's new password.
 *
 * @param endOtherSessions whether the account's sessions on other phones end too
 */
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
