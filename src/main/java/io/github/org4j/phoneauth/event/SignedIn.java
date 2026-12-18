package io.github.org4j.phoneauth.event;

import java.util.Locale;
import java.util.UUID;

public record SignedIn(
    UUID userId, UUID sessionId, String phoneNumber, Locale language, int level) {

  @Override
  public String toString() {
    return "SignedIn[userId=" + userId + ", level=" + level + "]";
  }
}
