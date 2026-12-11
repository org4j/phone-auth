package io.github.org4j.phoneauth.event;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record SignInLocked(
    @Nullable UUID accountId,
    @Nullable String phoneNumber,
    @Nullable Locale language,
    Duration lockout) {

  @Override
  public String toString() {
    return "SignInLocked[accountId=" + accountId + "]";
  }
}
