package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.property.PhoneAuthProperties;
import java.text.Normalizer;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

public final class Passwords {

  private final Argon2PasswordEncoder encoder;
  private final String dummy;

  public Passwords(PhoneAuthProperties.Passwords properties) {
    encoder =
        new Argon2PasswordEncoder(
            PhoneAuthConstants.PASSWORD_SALT_LENGTH,
            PhoneAuthConstants.PASSWORD_HASH_LENGTH,
            properties.parallelism(),
            properties.memoryMib() * PhoneAuthConstants.KIB_PER_MIB,
            properties.passes());
    dummy = encoder.encode(PhoneAuthConstants.DUMMY_PASSWORD);
  }

  // Length counts Unicode characters after NFC, so the same password typed on any keyboard is
  // the same password.
  String accepted(String password) {
    String normalized = Normalizer.normalize(password, Normalizer.Form.NFC);
    int length = normalized.codePointCount(0, normalized.length());
    if (length < PhoneAuthConstants.PASSWORD_MIN_LENGTH
        || length > PhoneAuthConstants.PASSWORD_MAX_LENGTH) {
      throw new GeneralException(PhoneAuthExceptionStatus.PASSWORD_WEAK);
    }
    return normalized;
  }

  String hash(String accepted) {
    return encoder.encode(accepted);
  }

  boolean matches(String password, String hash) {
    return encoder.matches(Normalizer.normalize(password, Normalizer.Form.NFC), hash);
  }

  // An unknown number costs the same hashing as a wrong password, so timing doesn't tell them
  // apart.
  void spendTimeOf(String password) {
    encoder.matches(password, dummy);
  }

  boolean outdated(String hash) {
    return encoder.upgradeEncoding(hash);
  }
}
