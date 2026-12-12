package io.github.org4j.phoneauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import io.github.org4j.phoneauth.entity.Account;
import io.github.org4j.phoneauth.entity.DeviceChallenge;
import io.github.org4j.phoneauth.entity.Phone;
import io.github.org4j.phoneauth.entity.Session;
import io.github.org4j.phoneauth.repository.AccountRepository;
import io.github.org4j.phoneauth.repository.DeviceChallengeRepository;
import io.github.org4j.phoneauth.repository.DeviceKeyRepository;
import io.github.org4j.phoneauth.repository.PhoneRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.repository.SessionSignatureRepository;
import io.github.org4j.phoneauth.service.AuthAccountService;
import io.github.org4j.phoneauth.service.AuthDeviceKeyService;
import io.github.org4j.phoneauth.service.AuthPhoneService;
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

  @Autowired AuthAccountService accountService;
  @Autowired AuthPhoneService phoneService;
  @Autowired AuthDeviceKeyService deviceKeyService;

  AccountRepository accounts;
  SessionRepository sessions;
  PhoneRepository phones;
  DeviceKeyRepository keys;
  DeviceChallengeRepository challenges;
  SessionSignatureRepository signatures;
  TransactionTemplate transaction;

  @BeforeEach
  void repositories() {
    accounts = field(accountService, "accounts");
    sessions = field(accountService, "sessions");
    phones = field(phoneService, "phones");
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
            "Account",
            "Phone",
            "Consent",
            "Session",
            "DeviceKey",
            "DeviceChallenge",
            "SessionSignature");
  }

  @Test
  void aNewRowWithATakenIdFailsAtTheInsertAndLeavesTheFirst() {
    Account first = account();
    Account taken = new Account(first.getId(), UUID.randomUUID().toString(), "other", "ru", 2);

    Throwable failure =
        catchThrowable(
            () ->
                transaction.executeWithoutResult(
                    status -> {
                      try {
                        accounts.saveAndFlush(taken);
                      } catch (DataIntegrityViolationException e) {
                        throw new IllegalStateException("at the insert", e);
                      }
                    }));

    assertThat(failure).hasMessage("at the insert");
    assertThat(accounts.findByIdAndClosedAtIsNull(first.getId()).orElseThrow().getPasswordHash())
        .isEqualTo("hash");
  }

  @Test
  void aWriteWithoutTheCallersTransactionRunsInItsOwn() {
    Account account = account();

    accounts.updateLanguageById(account.getId(), "ru");

    assertThat(accounts.findByIdAndClosedAtIsNull(account.getId()).orElseThrow().getLanguage())
        .isEqualTo("ru");
  }

  @Test
  void aReadAfterAnUpdateInTheSameTransactionSeesTheUpdate() {
    Account account = account();

    String read =
        transaction.execute(
            status -> {
              accounts.findByIdAndClosedAtIsNull(account.getId()).orElseThrow();
              accounts.updatePasswordHashById(account.getId(), "changed");
              return accounts
                  .findByIdAndClosedAtIsNull(account.getId())
                  .orElseThrow()
                  .getPasswordHash();
            });

    assertThat(read).isEqualTo("changed");
  }

  @Test
  void anAccountClosesOnceAndItsSessionsAreNoLongerOpen() {
    Account account = account();
    Session session = session(account, key(), 1);

    assertThat(accounts.updateClosedAtById(account.getId(), NOW)).isOne();
    assertThat(accounts.updateClosedAtById(account.getId(), NOW)).isZero();
    assertThat(sessions.findOpenById(session.getId())).isEmpty();
    assertThat(accounts.findByIdAndClosedAtIsNull(account.getId())).isEmpty();
  }

  @Test
  void theHighestLevelOnlyRises() {
    Account account = account();

    accounts.updateHighestLevelById(account.getId(), 0);
    assertThat(highestLevel(account)).isOne();
    accounts.updateHighestLevelById(account.getId(), 3);
    assertThat(highestLevel(account)).isEqualTo(3);
  }

  @Test
  void aSessionsLevelOnlyRisesAndOnlyWhileItIsOpen() {
    Account account = account();
    Session session = session(account, key(), 2);

    assertThat(sessions.updateLevelById(session.getId(), 1)).isZero();
    assertThat(sessions.updateLevelById(session.getId(), 2)).isZero();
    assertThat(sessions.updateLevelById(session.getId(), 3)).isOne();
    assertThat(sessions.findAccountIdById(session.getId())).contains(account.getId());
    sessions.updateEndedAtByAccountId(account.getId(), NOW);
    assertThat(sessions.updateLevelById(session.getId(), 4)).isZero();
  }

  @Test
  void endingTheOtherSessionsKeepsThisPhones() {
    Account account = account();
    String own = key();
    String other = key();
    session(account, own, 1);
    session(account, other, 1);

    sessions.updateEndedAtByAccountIdExceptKeyThumbprint(account.getId(), own, NOW);

    assertThat(sessions.findOpenByAccountIdAndKeyThumbprint(account.getId(), own)).isPresent();
    assertThat(sessions.findOpenByAccountIdAndKeyThumbprint(account.getId(), other)).isEmpty();
  }

  @Test
  void aSessionEndsOnceByItsPhone() {
    Account account = account();
    Session session = session(account, key(), 1);

    assertThat(
            sessions.updateEndedAtByAccountIdAndPhoneId(account.getId(), session.getPhoneId(), NOW))
        .isOne();
    assertThat(
            sessions.updateEndedAtByAccountIdAndPhoneId(account.getId(), session.getPhoneId(), NOW))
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
  void aPhoneKeepsItsFirstKey() {
    Phone phone = phone(account(), key());

    assertThat(keys.insert(phone.getId(), "first", "attestation", NOW)).isOne();
    assertThat(keys.insert(phone.getId(), "second", "attestation", NOW)).isZero();
    assertThat(keys.findPublicKeyByPhoneId(phone.getId())).contains("first");
  }

  @Test
  void aSignatureKeepsTheLatestTime() {
    Session session = session(account(), key(), 1);

    signatures.upsert(session.getId(), NOW);
    signatures.upsert(session.getId(), NOW.plusSeconds(5));

    assertThat(signatures.findSignedAtBySessionId(session.getId())).contains(NOW.plusSeconds(5));
  }

  private Account account() {
    return accounts.saveAndFlush(
        new Account(UUID.randomUUID(), UUID.randomUUID().toString(), "hash", "uz", 1));
  }

  private Phone phone(Account account, String key) {
    return phones.saveAndFlush(new Phone(UUID.randomUUID(), account.getId(), key, "device"));
  }

  private Session session(Account account, String key, int level) {
    return sessions.saveAndFlush(
        new Session(UUID.randomUUID(), account.getId(), phone(account, key).getId(), key, level));
  }

  // A phone has one open session, of any account: each test takes keys of its own.
  private static String key() {
    return UUID.randomUUID().toString();
  }

  private String challenge(String key, Instant expiresAt) {
    String hash = UUID.randomUUID().toString();
    challenges.saveAndFlush(new DeviceChallenge(hash, key, expiresAt));
    return hash;
  }

  private int highestLevel(Account account) {
    return accounts.findByIdAndClosedAtIsNull(account.getId()).orElseThrow().getHighestLevel();
  }

  @SuppressWarnings("unchecked")
  private static <T> T field(Object service, String name) {
    return (T) Objects.requireNonNull(ReflectionTestUtils.getField(service, name));
  }
}
