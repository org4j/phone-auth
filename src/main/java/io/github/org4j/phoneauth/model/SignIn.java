package io.github.org4j.phoneauth.model;

import java.util.Locale;

public record SignIn(
    String stepToken,
    String phoneNumber,
    String password,
    Locale language,
    String key,
    String deviceId) {

  @Override
  public String toString() {
    return "SignIn[]";
  }
}
