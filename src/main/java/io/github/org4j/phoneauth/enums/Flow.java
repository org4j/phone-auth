package io.github.org4j.phoneauth.enums;

/** What a code opens: each step token is good for its own flow only. */
public enum Flow {
  SIGN_UP,
  SIGN_IN,
  RECOVERY,
  PASSWORD_CHANGE,
  DELETION
}
