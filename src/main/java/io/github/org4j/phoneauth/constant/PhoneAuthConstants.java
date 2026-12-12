package io.github.org4j.phoneauth.constant;

import java.time.Duration;

public final class PhoneAuthConstants {

  public static final String PROPERTIES_PREFIX = "org4j.phone-auth";
  public static final String REQUEST_TABLE = "request_key";
  public static final int FIRST_LEVEL = 1;

  public static final String LABEL_SEPARATOR = ", ";
  public static final int LABEL_MAX_LENGTH = 100;
  public static final String KEYED_HASH = "HmacSHA256";
  public static final String SEPARATOR = "|";
  public static final String NOTE_SEPARATOR = ":";

  public static final String PASSWORD_FAILURES = "password-failures";
  public static final String PASSWORD_LOCK = "password-lock";
  public static final Duration PASSWORD_FAILURE_WINDOW = Duration.ofHours(24);
  public static final int PASSWORD_MIN_LENGTH = 8;
  public static final int PASSWORD_MAX_LENGTH = 64;
  public static final int PASSWORD_SALT_LENGTH = 16;
  public static final int PASSWORD_HASH_LENGTH = 32;
  public static final int KIB_PER_MIB = 1024;
  public static final String DUMMY_PASSWORD = "not a password of anyone";

  public static final String TICKET = "ticket";
  public static final Duration TICKET_LIFETIME = Duration.ofSeconds(60);
  public static final int TICKET_BYTES = 32;

  public static final String REQUEST_CODE = "requestCode";
  public static final String SIGN_UP = "signUp";
  public static final String CHANGE_PASSWORD = "changePassword";
  public static final String DELETE_ACCOUNT = "deleteAccount";
  public static final String PURGE_EVERY = "PT1H";
  public static final String CHALLENGE_PURGE_EVERY = "PT10M";

  public static final String DEVICE_KEY_ALGORITHM = "EC";
  public static final int DEVICE_KEY_CURVE_BITS = 256;
  public static final String DEVICE_SIGNATURE_ALGORITHM = "SHA256withECDSA";
  public static final String KEY_BINDING_DIGEST = "SHA-256";
  public static final int CHALLENGE_BYTES = 32;
  public static final Duration CHALLENGE_LIFETIME = Duration.ofSeconds(60);
  public static final String TEST_CHANNEL = "test";
  public static final String TEST_CODE_MISSING = "Test numbers need a test code";

  private PhoneAuthConstants() {}
}
