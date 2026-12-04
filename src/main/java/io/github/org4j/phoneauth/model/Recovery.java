package io.github.org4j.phoneauth.model;

/**
 * A new password with a code, for a customer who can't sign in; a session on this phone follows.
 */
public record Recovery(
    String stepToken, String phoneNumber, String newPassword, String key, String deviceId) {

  @Override
  public String toString() {
    return "Recovery[]";
  }
}
