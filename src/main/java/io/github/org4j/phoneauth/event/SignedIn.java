package io.github.org4j.phoneauth.event;

import java.util.Locale;
import java.util.UUID;

/** Published after a sign-in or a recovery opens a session. */
public record SignedIn(
    UUID accountId, UUID sessionId, String phoneNumber, Locale language, int level) {

  @Override
  public String toString() {
    return "SignedIn[accountId=" + accountId + ", level=" + level + "]";
  }
}
