package io.github.org4j.phoneauth.model;

import java.util.Locale;
import java.util.UUID;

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
