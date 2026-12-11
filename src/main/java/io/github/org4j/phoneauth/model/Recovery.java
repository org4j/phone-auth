package io.github.org4j.phoneauth.model;

import java.util.Locale;

public record Recovery(
    String stepToken,
    String phoneNumber,
    String newPassword,
    Locale language,
    String key,
    String deviceId) {

  @Override
  public String toString() {
    return "Recovery[]";
  }
}
