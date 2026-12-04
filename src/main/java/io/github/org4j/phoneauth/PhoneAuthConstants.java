package io.github.org4j.phoneauth;

import java.time.Duration;

public final class PhoneAuthConstants {

  public static final String PROPERTIES_PREFIX = "org4j.phone-auth";
  public static final String REQUEST_TABLE = "request_key";
  public static final int FIRST_LEVEL = 1;

  static final String LABEL_SEPARATOR = ", ";
  static final int LABEL_MAX_LENGTH = 100;
  static final String KEYED_HASH = "HmacSHA256";
  static final String SEPARATOR = "|";
  static final String NOTE_SEPARATOR = ":";
  static final String LOG_NOT_SENT = "{} sent no code for {}: {}";

  static final String PASSWORD_FAILURES = "password-failures";
  static final String PASSWORD_LOCK = "password-lock";
  static final Duration PASSWORD_FAILURE_WINDOW = Duration.ofHours(24);
  static final int PASSWORD_MIN_LENGTH = 8;
  static final int PASSWORD_MAX_LENGTH = 64;
  static final int PASSWORD_SALT_LENGTH = 16;
  static final int PASSWORD_HASH_LENGTH = 32;
  static final int KIB_PER_MIB = 1024;
  static final String DUMMY_PASSWORD = "not a password of anyone";

  static final String TICKET = "ticket";
  static final Duration TICKET_LIFETIME = Duration.ofSeconds(60);
  static final int TICKET_BYTES = 32;

  static final String REQUEST_CODE = "requestCode";
  static final String SIGN_UP = "signUp";
  static final String CHANGE_PASSWORD = "changePassword";
  static final String DELETE_ACCOUNT = "deleteAccount";
  static final String PURGE_EVERY = "PT1H";
  static final String TEST_CHANNEL = "test";
  static final String TEST_CODE_MISSING = "Test numbers need a test code";

  static final String ACCOUNT_COLUMNS =
      "id, phone_number_hash, password_hash, language, highest_level";
  static final String ACCOUNT_OPEN_EXISTS =
      "SELECT EXISTS (SELECT 1 FROM %1$s.account"
          + " WHERE phone_number_hash = :hash AND closed_at IS NULL)";
  static final String ACCOUNT_OPEN_BY_HASH =
      "SELECT "
          + ACCOUNT_COLUMNS
          + " FROM %1$s.account"
          + " WHERE phone_number_hash = :hash AND closed_at IS NULL";
  static final String ACCOUNT_OPEN_BY_ID =
      "SELECT " + ACCOUNT_COLUMNS + " FROM %1$s.account WHERE id = :id AND closed_at IS NULL";
  static final String ACCOUNT_INSERT =
      "INSERT INTO %1$s.account"
          + " (id, phone_number_hash, password_hash, language, highest_level, created_at)"
          + " VALUES (:id, :hash, :password, :language, :level, :now)";
  static final String ACCOUNT_PASSWORD =
      "UPDATE %1$s.account SET password_hash = :password WHERE id = :id";
  static final String ACCOUNT_LANGUAGE =
      "UPDATE %1$s.account SET language = :language WHERE id = :id";
  static final String ACCOUNT_CLOSE =
      "UPDATE %1$s.account SET closed_at = :now WHERE id = :id AND closed_at IS NULL";
  static final String SESSION_END_ALL =
      "UPDATE %1$s.session SET ended_at = :now WHERE account_id = :account AND ended_at IS NULL";
  static final String ACCOUNT_RAISE =
      "UPDATE %1$s.account SET highest_level = :level WHERE id = :id AND highest_level < :level";
  static final String PHONE_FIND =
      "SELECT id FROM %1$s.phone WHERE account_id = :account AND key_thumbprint = :key";
  static final String PHONE_INSERT =
      "INSERT INTO %1$s.phone (id, account_id, key_thumbprint, device_id, created_at)"
          + " VALUES (:id, :account, :key, :device, :now)";
  static final String CONSENT_INSERT =
      "INSERT INTO %1$s.consent"
          + " (id, account_id, kind, text_version, device_id, network_address, created_at)"
          + " VALUES (:id, :account, :kind, :version, :device, :address, :now)";
  static final String SESSION_COLUMNS =
      "s.id, s.account_id, s.phone_id, s.key_thumbprint AS key, s.level";
  static final String SESSION_OPEN_BY_ID =
      "SELECT "
          + SESSION_COLUMNS
          + " FROM %1$s.session s"
          + " JOIN %1$s.account a ON a.id = s.account_id"
          + " WHERE s.id = :id AND s.ended_at IS NULL AND a.closed_at IS NULL";
  static final String SESSION_OPEN_ON_KEY =
      "SELECT "
          + SESSION_COLUMNS
          + " FROM %1$s.session s"
          + " JOIN %1$s.account a ON a.id = s.account_id"
          + " WHERE s.account_id = :account AND s.key_thumbprint = :key"
          + " AND s.ended_at IS NULL AND a.closed_at IS NULL";
  static final String SESSION_INSERT =
      "INSERT INTO %1$s.session (id, account_id, phone_id, key_thumbprint, level, created_at)"
          + " VALUES (:id, :account, :phone, :key, :level, :now)";
  static final String SESSION_END_ON_PHONE =
      "UPDATE %1$s.session SET ended_at = :now WHERE key_thumbprint = :key AND ended_at IS NULL";
  static final String SESSION_END =
      "UPDATE %1$s.session SET ended_at = :now"
          + " WHERE account_id = :account AND key_thumbprint = :key AND ended_at IS NULL";
  static final String SESSION_END_OTHERS =
      "UPDATE %1$s.session SET ended_at = :now"
          + " WHERE account_id = :account AND key_thumbprint <> :key AND ended_at IS NULL";

  private PhoneAuthConstants() {}
}
