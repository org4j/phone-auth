package io.github.org4j.phoneauth.event;

import java.util.Locale;
import java.util.UUID;

/** Published after a sign-up commits. */
public record AccountOpened(UUID accountId, String phoneNumber, Locale language) {

  @Override
  public String toString() {
    return "AccountOpened[accountId=" + accountId + "]";
  }
}
