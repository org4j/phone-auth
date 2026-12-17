package io.github.org4j.phoneauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.org4j.phoneauth.entity.Device;
import io.github.org4j.phoneauth.entity.DeviceChallenge;
import io.github.org4j.phoneauth.entity.Session;
import io.github.org4j.phoneauth.entity.User;
import io.github.org4j.phoneauth.repository.DeviceChallengeRepository;
import io.github.org4j.phoneauth.repository.DeviceKeyRepository;
import io.github.org4j.phoneauth.repository.DeviceRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.repository.SessionSignatureRepository;
import io.github.org4j.phoneauth.repository.UserRepository;
import io.github.org4j.phoneauth.service.AuthDeviceKeyService;
import io.github.org4j.phoneauth.service.AuthDeviceService;
import io.github.org4j.phoneauth.service.AuthUserService;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.metamodel.EntityType;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** The repositories the services were built with, against the tables. */
@SpringBootTest(classes = TestApp.class)
class PhoneAuthRepositoryIT {

  static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

  @DynamicPropertySource
  static void stores(DynamicPropertyRegistry registry) {
    PhoneAuthIT.stores(registry);
  }

  @Autowired
  @Qualifier("authEntityManagerFactory")
  EntityManagerFactory entities;

  @Autowired
  @Qualifier("authTransactionManager")
  PlatformTransactionManager transactionManager;

  @Autowired AuthUserService userService;
  @Autowired AuthDeviceService phoneService;
  @Autowired AuthDeviceKeyService deviceKeyService;

  UserRepository users;
  SessionRepository sessions;
  DeviceRepository devices;
  DeviceKeyRepository keys;
  DeviceChallengeRepository challenges;
  SessionSignatureRepository signatures;
  TransactionTemplate transaction;

  @BeforeEach
  void repositories() {
    users = field(userService, "users");
    sessions = field(userService, "sessions");
    devices = field(phoneService, "devices");
    keys = field(deviceKeyService, "keys");
    challenges = field(deviceKeyService, "challenges");
    signatures = field(deviceKeyService, "signatures");
    transaction = new TransactionTemplate(transactionManager);
  }

  @Test
  void everyTableHasItsEntity() {
    assertThat(entities.getMetamodel().getEntities())
        .extracting(EntityType::getName)
        .containsExactlyInAnyOrder(
            "User",
            "Device",
            "Consent",
            "Session",
            "DeviceKey",
            "DeviceChallenge",
            "SessionSignature");
  }

  @Test
  void aNewRowWithATakenIdFailsAtTheInsertAndLeavesTheFirst() {
    User first = user();
    User taken = new User(first.getId(), UUID.randomUUID().toString(), "other", "ru", 2);

    Throwable failure =
        catchThrowable(
            () ->
                transaction.executeWithoutResult(
                    status -> {
                      try {
                        users.saveAndFlush(taken);
                      } catch (DataIntegrityViolationException e) {
                        throw new IllegalStateException("at the insert", e);
                      }
                    }));

    assertThat(failure).hasMessage("at the insert");
    assertThat(users.findByIdAndClosedAtIsNull(first.getId()).orElseThrow().getPasswordHash())
        .isEqualTo("hash");
  }

  @Test
  void aWriteWithoutTheCallersTransactionRunsInItsOwn() {
    User user = user();

    users.updateLanguageById(user.getId(), "ru");

    assertThat(users.findByIdAndClosedAtIsNull(user.getId()).orElseThrow().getLanguage())
        .isEqualTo("ru");
  }

  @Test
  void aReadAfterAnUpdateInTheSameTransactionSeesTheUpdate() {
    User user = user();

    String read =
        transaction.execute(
            status -> {
              users.findByIdAndClosedAtIsNull(user.getId()).orElseThrow();
              users.updatePasswordHashById(user.getId(), "changed");
              return users.findByIdAndClosedAtIsNull(user.getId()).orElseThrow().getPasswordHash();
            });

    assertThat(read).isEqualTo("changed");
  }

  @Test
  void aUserClosesOnceAndItsSessionsAreNoLongerOpen() {
    User user = user();
    Session session = session(user, key(), 1);

    assertThat(users.updateClosedAtById(user.getId(), NOW)).isOne();
    assertThat(users.updateClosedAtById(user.getId(), NOW)).isZero();
    assertThat(sessions.findOpenById(session.getId())).isEmpty();
    assertThat(users.findByIdAndClosedAtIsNull(user.getId())).isEmpty();
  }

  @Test
  void theHighestLevelOnlyRises() {
    User user = user();

    users.updateHighestLevelById(user.getId(), 0);
    assertThat(highestLevel(user)).isOne();
    users.updateHighestLevelById(user.getId(), 3);
    assertThat(highestLevel(user)).isEqualTo(3);
  }

  @Test
  void aSessionsLevelOnlyRisesAndOnlyWhileItIsOpen() {
    User user = user();
    Session session = session(user, key(), 2);

    assertThat(sessions.updateLevelById(session.getId(), 1)).isZero();
    assertThat(sessions.updateLevelById(session.getId(), 2)).isZero();
    assertThat(sessions.updateLevelById(session.getId(), 3)).isOne();
    assertThat(sessions.findUserIdById(session.getId())).contains(user.getId());
    sessions.updateEndedAtByUserId(user.getId(), NOW);
    assertThat(sessions.updateLevelById(session.getId(), 4)).isZero();
  }

  @Test
  void endingTheOtherSessionsKeepsThisPhones() {
    User user = user();
    String own = key();
    String other = key();
    session(user, own, 1);
    session(user, other, 1);

    sessions.updateEndedAtByUserIdExceptKeyThumbprint(user.getId(), own, NOW);

    assertThat(sessions.findOpenByUserIdAndKeyThumbprint(user.getId(), own)).isPresent();
    assertThat(sessions.findOpenByUserIdAndKeyThumbprint(user.getId(), other)).isEmpty();
  }

  @Test
  void aSessionEndsOnceByItsPhone() {
    User user = user();
    Session session = session(user, key(), 1);

    assertThat(sessions.updateEndedAtByUserIdAndDeviceId(user.getId(), session.getDeviceId(), NOW))
        .isOne();
    assertThat(sessions.updateEndedAtByUserIdAndDeviceId(user.getId(), session.getDeviceId(), NOW))
        .isZero();
  }

  @Test
  void aChallengeIsSpentOnceByItsKeyBeforeItExpires() {
    String live = challenge("key", NOW.plusSeconds(60));
    String expired = challenge("key", NOW.minusSeconds(1));

    assertThat(challenges.deleteUnexpiredByChallengeHashAndKeyThumbprint(live, "other", NOW))
        .isZero();
    assertThat(challenges.deleteUnexpiredByChallengeHashAndKeyThumbprint(live, "key", NOW)).isOne();
    assertThat(challenges.deleteUnexpiredByChallengeHashAndKeyThumbprint(live, "key", NOW))
        .isZero();
    assertThat(challenges.deleteUnexpiredByChallengeHashAndKeyThumbprint(expired, "key", NOW))
        .isZero();
  }

  @Test
  void thePurgeDeletesOnlyExpiredChallenges() {
    String live = challenge("key", NOW.plusSeconds(60));
    String expired = challenge("key", NOW.minusSeconds(1));

    challenges.deleteExpired(NOW);

    Instant before = NOW.minus(Duration.ofHours(1));
    assertThat(challenges.deleteUnexpiredByChallengeHashAndKeyThumbprint(expired, "key", before))
        .isZero();
    assertThat(challenges.deleteUnexpiredByChallengeHashAndKeyThumbprint(live, "key", before))
        .isOne();
  }

  @Test
  void aDeviceKeepsItsFirstKey() {
    Device device = device(user(), key());

    assertThat(keys.insert(device.getId(), "first", "attestation", NOW)).isOne();
    assertThat(keys.insert(device.getId(), "second", "attestation", NOW)).isZero();
    assertThat(keys.findPublicKeyByDeviceId(device.getId())).contains("first");
  }

  @Test
  void aSignatureKeepsTheLatestTime() {
    Session session = session(user(), key(), 1);

    signatures.upsert(session.getId(), NOW);
    signatures.upsert(session.getId(), NOW.plusSeconds(5));

    assertThat(signatures.findSignedAtBySessionId(session.getId())).contains(NOW.plusSeconds(5));
  }

  private User user() {
    return users.saveAndFlush(
        new User(UUID.randomUUID(), UUID.randomUUID().toString(), "hash", "uz", 1));
  }

  private Device device(User user, String key) {
    return devices.saveAndFlush(new Device(UUID.randomUUID(), user.getId(), key));
  }

  private Session session(User user, String key, int level) {
    return sessions.saveAndFlush(
        new Session(UUID.randomUUID(), user.getId(), device(user, key).getId(), key, level));
  }

  // A device has one open session, of any user: each test takes keys of its own.
  private static String key() {
    return UUID.randomUUID().toString();
  }

  private String challenge(String key, Instant expiresAt) {
    String hash = UUID.randomUUID().toString();
    challenges.saveAndFlush(new DeviceChallenge(hash, key, expiresAt));
    return hash;
  }

  private int highestLevel(User user) {
    return users.findByIdAndClosedAtIsNull(user.getId()).orElseThrow().getHighestLevel();
  }

  @SuppressWarnings("unchecked")
  private static <T> T field(Object service, String name) {
    return (T) Objects.requireNonNull(ReflectionTestUtils.getField(service, name));
  }
}
