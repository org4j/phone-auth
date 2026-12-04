package io.github.org4j.phoneauth.model;

public record SignIn(
    String stepToken, String phoneNumber, String password, String key, String deviceId) {

  @Override
  public String toString() {
    return "SignIn[]";
  }
}
