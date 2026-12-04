package io.github.org4j.phoneauth.model;

import java.util.Locale;
import java.util.UUID;

/**
 * Opens an account at level 1 on this phone, with the consent given.
 *
 * @param deviceId the phone's own id, kept with it
 * @param address where the consent was given from
 */
public record SignUp(
    String stepToken,
    String phoneNumber,
    String password,
    Locale language,
    String consentKind,
    String consentVersion,
    String key,
    String deviceId,
    String address,
    UUID requestId) {

  @Override
  public String toString() {
    return "SignUp[consent=" + consentKind + "]";
  }
}
