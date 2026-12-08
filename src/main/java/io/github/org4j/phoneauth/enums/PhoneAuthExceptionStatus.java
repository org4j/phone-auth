package io.github.org4j.phoneauth.enums;

import io.github.org4j.error.exception.StatusThrowable;

public enum PhoneAuthExceptionStatus implements StatusThrowable {
  CODE_INVALID,
  CODE_LOCKED,
  CODE_TOO_SOON,
  STEP_INVALID,
  PROVIDER_UNAVAILABLE,
  ACCOUNT_EXISTS,
  PASSWORD_WEAK,
  CREDENTIALS_INVALID,
  PASSWORD_LOCKED,
  SESSION_INVALID,
  LEVEL_TOO_LOW;

  @Override
  public String getType() {
    return name();
  }
}
