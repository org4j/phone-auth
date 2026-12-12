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

  public static final String ACCOUNT_COLUMNS =
      "id, phone_number_hash, password_hash, language, highest_level";
  public static final String ACCOUNT_OPEN_EXISTS =
      "SELECT EXISTS (SELECT 1 FROM %1$s.account"
          + " WHERE phone_number_hash = :hash AND closed_at IS NULL)";
  public static final String ACCOUNT_OPEN_BY_HASH =
      "SELECT "
          + ACCOUNT_COLUMNS
          + " FROM %1$s.account"
          + " WHERE phone_number_hash = :hash AND closed_at IS NULL";
  public static final String ACCOUNT_IDS_BY_HASH =
      "SELECT id FROM %1$s.account WHERE phone_number_hash = :hash ORDER BY created_at DESC";
  public static final String ACCOUNT_OPEN_BY_ID =
      "SELECT " + ACCOUNT_COLUMNS + " FROM %1$s.account WHERE id = :id AND closed_at IS NULL";
  public static final String ACCOUNT_INSERT =
      "INSERT INTO %1$s.account"
          + " (id, phone_number_hash, password_hash, language, highest_level, created_at)"
          + " VALUES (:id, :hash, :password, :language, :level, :now)";
  public static final String ACCOUNT_PASSWORD =
      "UPDATE %1$s.account SET password_hash = :password WHERE id = :id";
  public static final String ACCOUNT_LANGUAGE =
      "UPDATE %1$s.account SET language = :language WHERE id = :id";
  public static final String ACCOUNT_CLOSE =
      "UPDATE %1$s.account SET closed_at = :now WHERE id = :id AND closed_at IS NULL";
  public static final String SESSION_END_ALL =
      "UPDATE %1$s.session SET ended_at = :now WHERE account_id = :account AND ended_at IS NULL";
  public static final String ACCOUNT_RAISE =
      "UPDATE %1$s.account SET highest_level = :level WHERE id = :id AND highest_level < :level";
  public static final String PHONE_FIND =
      "SELECT id FROM %1$s.phone WHERE account_id = :account AND key_thumbprint = :key";
  public static final String PHONE_INSERT =
      "INSERT INTO %1$s.phone (id, account_id, key_thumbprint, device_id, created_at)"
          + " VALUES (:id, :account, :key, :device, :now)";
  public static final String DEVICE_KEY_FIND =
      "SELECT public_key FROM %1$s.device_key WHERE phone_id = :phone";
  public static final String DEVICE_KEY_INSERT =
      "INSERT INTO %1$s.device_key (phone_id, public_key, attestation, created_at)"
          + " VALUES (:phone, :key, :attestation, :now) ON CONFLICT (phone_id) DO NOTHING";
  public static final String CHALLENGE_INSERT =
      "INSERT INTO %1$s.device_challenge (challenge_hash, key_thumbprint, expires_at)"
          + " VALUES (:hash, :key, :expires)";
  public static final String CHALLENGE_SPEND =
      "DELETE FROM %1$s.device_challenge"
          + " WHERE challenge_hash = :hash AND key_thumbprint = :key AND expires_at > :now";
  public static final String CHALLENGE_PURGE =
      "DELETE FROM %1$s.device_challenge WHERE expires_at <= :now";
  public static final String SIGNATURE_UPSERT =
      "INSERT INTO %1$s.session_signature (session_id, signed_at) VALUES (:session, :now)"
          + " ON CONFLICT (session_id) DO UPDATE SET signed_at = EXCLUDED.signed_at";
  public static final String SIGNATURE_FIND =
      "SELECT signed_at FROM %1$s.session_signature WHERE session_id = :session";
  public static final String CONSENT_INSERT =
      "INSERT INTO %1$s.consent"
          + " (id, account_id, kind, text_version, device_id, network_address, created_at)"
          + " VALUES (:id, :account, :kind, :version, :device, :address, :now)";
  public static final String SESSION_COLUMNS =
      "s.id, s.account_id, s.phone_id, s.key_thumbprint AS key, s.level";
  public static final String SESSION_OPEN_BY_ID =
      "SELECT "
          + SESSION_COLUMNS
          + " FROM %1$s.session s"
          + " JOIN %1$s.account a ON a.id = s.account_id"
          + " WHERE s.id = :id AND s.ended_at IS NULL AND a.closed_at IS NULL";
  public static final String SESSION_OPEN_ON_KEY =
      "SELECT "
          + SESSION_COLUMNS
          + " FROM %1$s.session s"
          + " JOIN %1$s.account a ON a.id = s.account_id"
          + " WHERE s.account_id = :account AND s.key_thumbprint = :key"
          + " AND s.ended_at IS NULL AND a.closed_at IS NULL";
  public static final String SESSION_OPEN_BY_KEY =
      "SELECT "
          + SESSION_COLUMNS
          + " FROM %1$s.session s"
          + " JOIN %1$s.account a ON a.id = s.account_id"
          + " WHERE s.key_thumbprint = :key AND s.ended_at IS NULL AND a.closed_at IS NULL";
  public static final String SESSION_RAISE =
      "UPDATE %1$s.session SET level = :level"
          + " WHERE id = :id AND ended_at IS NULL AND level < :level RETURNING account_id";
  public static final String SESSION_END_BY_PHONE_ID =
      "UPDATE %1$s.session SET ended_at = :now"
          + " WHERE account_id = :account AND phone_id = :phone AND ended_at IS NULL";
  public static final String PHONE_BY_ID =
      "SELECT id, account_id, key_thumbprint, device_id FROM %1$s.phone"
          + " WHERE id = :id AND account_id = :account";
  public static final String SESSION_INSERT =
      "INSERT INTO %1$s.session (id, account_id, phone_id, key_thumbprint, level, created_at)"
          + " VALUES (:id, :account, :phone, :key, :level, :now)";
  public static final String SESSION_END_ON_PHONE =
      "UPDATE %1$s.session SET ended_at = :now WHERE key_thumbprint = :key AND ended_at IS NULL";
  public static final String SESSION_END =
      "UPDATE %1$s.session SET ended_at = :now"
          + " WHERE account_id = :account AND key_thumbprint = :key AND ended_at IS NULL";
  public static final String SESSION_END_OTHERS =
      "UPDATE %1$s.session SET ended_at = :now"
          + " WHERE account_id = :account AND key_thumbprint <> :key AND ended_at IS NULL";

  private PhoneAuthConstants() {}
}
