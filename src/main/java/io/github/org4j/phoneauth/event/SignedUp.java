package io.github.org4j.phoneauth.event;

import java.util.Locale;
import java.util.UUID;

public record SignedUp(UUID userId, String phoneNumber, Locale language) {

  @Override
  public String toString() {
    return "SignedUp[userId=" + userId + "]";
  }
}
