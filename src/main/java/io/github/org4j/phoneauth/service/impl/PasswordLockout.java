package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.property.PhoneAuthProperties;
import io.github.org4j.valkey.ValkeyKeys;
import java.time.Duration;

/** Wrong passwords in a row, per number, and the lockout they lead to. */
public final class PasswordLockout {

  private final ValkeyKeys valkey;
  private final PhoneAuthProperties.Passwords properties;

  public PasswordLockout(ValkeyKeys valkey, PhoneAuthProperties.Passwords properties) {
    this.valkey = valkey;
    this.properties = properties;
  }

  void refuseWhileLocked(String phoneNumberHash) {
    valkey
        .expiresIn(PhoneAuthConstants.PASSWORD_LOCK, phoneNumberHash)
        .ifPresent(
            wait -> {
              throw new GeneralException(PhoneAuthExceptionStatus.PASSWORD_LOCKED).retryAfter(wait);
            });
  }

  /** Counts a wrong password; whether it locked sign-in. */
  boolean failed(String phoneNumberHash) {
    long failures =
        valkey.increment(
            PhoneAuthConstants.PASSWORD_FAILURES,
            phoneNumberHash,
            PhoneAuthConstants.PASSWORD_FAILURE_WINDOW);
    if (failures >= properties.wrongAllowed()) {
      valkey.increment(PhoneAuthConstants.PASSWORD_LOCK, phoneNumberHash, properties.lockout());
      valkey.reset(PhoneAuthConstants.PASSWORD_FAILURES, phoneNumberHash);
      return true;
    }
    return false;
  }

  Duration lockout() {
    return properties.lockout();
  }

  void succeeded(String phoneNumberHash) {
    valkey.reset(PhoneAuthConstants.PASSWORD_FAILURES, phoneNumberHash);
  }
}
