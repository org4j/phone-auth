package io.github.org4j.phoneauth.model;

import java.util.Locale;

public record Recovery(
    String flowToken, String phoneNumber, String newPassword, Locale language, String key) {

  @Override
  public String toString() {
    return "Recovery[]";
  }
}
