package io.github.org4j.phoneauth.event;

import java.time.Duration;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Published when wrong passwords lock sign-in for a number.
 *
 * @param accountId the number's account, when it has one
 * @param phoneNumber the number, when the request that locked it carried it
 */
public record SignInLocked(
    @Nullable UUID accountId, @Nullable String phoneNumber, Duration lockout) {

  @Override
  public String toString() {
    return "SignInLocked[accountId=" + accountId + "]";
  }
}
