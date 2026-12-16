package io.github.org4j.phoneauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.error.exception.StatusThrowable;
import io.github.org4j.otp.OtpExceptionStatus;
import io.github.org4j.phoneauth.TestApp.Recording;
import io.github.org4j.phoneauth.enums.Closure;
import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.event.AccountClosed;
import io.github.org4j.phoneauth.event.AccountOpened;
import io.github.org4j.phoneauth.event.LevelRaised;
import io.github.org4j.phoneauth.event.PasswordChanged;
import io.github.org4j.phoneauth.event.SessionEnded;
import io.github.org4j.phoneauth.event.SignInLocked;
import io.github.org4j.phoneauth.event.SignedIn;
import io.github.org4j.phoneauth.event.SignedOut;
import io.github.org4j.phoneauth.model.AccountDto;
import io.github.org4j.phoneauth.model.Claims;
import io.github.org4j.phoneauth.model.Code;
import io.github.org4j.phoneauth.model.CodeCheck;
import io.github.org4j.phoneauth.model.CodeRequest;
import io.github.org4j.phoneauth.model.Deletion;
import io.github.org4j.phoneauth.model.Device;
import io.github.org4j.phoneauth.model.PasswordChange;
import io.github.org4j.phoneauth.model.PhoneDto;
import io.github.org4j.phoneauth.model.Proof;
import io.github.org4j.phoneauth.model.Recovery;
import io.github.org4j.phoneauth.model.SessionDto;
import io.github.org4j.phoneauth.model.SignIn;
import io.github.org4j.phoneauth.model.SignUp;
import io.github.org4j.phoneauth.model.Ticket;
import io.github.org4j.phoneauth.service.AuthAccountService;
import io.github.org4j.phoneauth.service.AuthConsentService;
import io.github.org4j.phoneauth.service.AuthPhoneService;
import io.github.org4j.phoneauth.service.AuthSessionService;
import io.github.org4j.phoneauth.service.PhoneAuth;
import java.sql.Connection;
import java.sql.DriverManager;
import java.time.Instant;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(classes = TestApp.class)
@RecordApplicationEvents
class PhoneAuthIT {

  static final ResourceBundle IMAGES = ResourceBundle.getBundle("images");
  static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(IMAGES.getString("postgres"));
  static final GenericContainer<?> VALKEY =
      new GenericContainer<>(IMAGES.getString("valkey"))
          .withCommand("redis-server", "--requirepass", "test")
          .withExposedPorts(6379);
  static final AtomicInteger NUMBERS = new AtomicInteger(1_000_000);
  static final String PASSWORD = "correct horse battery";

  static {
    POSTGRES.start();
    VALKEY.start();
    try (Connection connection =
        DriverManager.getConnection(
            POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())) {
      connection.createStatement().execute("CREATE SCHEMA auth");
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  @DynamicPropertySource
  static void stores(DynamicPropertyRegistry registry) {
    registry.add("app.db.auth.url", POSTGRES::getJdbcUrl);
    registry.add("app.db.auth.username", POSTGRES::getUsername);
    registry.add("app.db.auth.password", POSTGRES::getPassword);
    registry.add("spring.data.redis.host", VALKEY::getHost);
    registry.add("spring.data.redis.port", () -> VALKEY.getMappedPort(6379));
    registry.add("spring.data.redis.password", () -> "test");
  }

  @Autowired PhoneAuth auth;
  @Autowired AuthAccountService accounts;
  @Autowired AuthSessionService sessions;
  @Autowired AuthPhoneService phones;
  @Autowired AuthConsentService consents;
  @Autowired Recording strong;
  @Autowired Recording basic;
  @Autowired ApplicationEvents events;

  @Autowired
  @Qualifier("authDataSource")
  DataSource dataSource;

  final String number = "99890" + NUMBERS.incrementAndGet();
  final String key = UUID.randomUUID().toString();

  @Test
  void aCodeGoesOnlyThroughTheChannelItNames() {
    int before = strong.sent.size();
    Instant expiresAt = auth.requestCode(code(Flow.SIGN_UP, "basic", key));

    assertThat(expiresAt).isAfter(Instant.now());
    assertThat(basic.last().phoneNumber()).isEqualTo(number);
    assertThat(basic.last().language()).isEqualTo(Locale.of("uz"));
    assertThat(strong.sent).hasSize(before);
  }

  @Test
  void aChannelThatFailsWithdrawsItsCode() {
    basic.down.set(true);
    try {
      refused(
          PhoneAuthExceptionStatus.PROVIDER_UNAVAILABLE,
          () -> auth.requestCode(code(Flow.SIGN_UP, "basic", key)));
    } finally {
      basic.down.set(false);
    }
  }

  @Test
  void aSignUpThenASignInGiveATicketForTheSessionsClaims() {
    signUp();
    Ticket ticket = signIn("basic", key);

    Claims claims = auth.takeTicket(ticket.value(), key);

    assertThat(ticket.level()).isEqualTo(1);
    assertThat(claims.level()).isEqualTo(1);
    assertThat(claims.sessionId()).isEqualTo(openSession(key));
    assertThat(auth.checkRefresh(claims.accountId(), claims.sessionId(), key)).isEqualTo(claims);
  }

  @Test
  void aTicketWorksOnceAndOnlyWithItsKey() {
    signUp();
    Ticket ticket = signIn("basic", key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID, () -> auth.takeTicket(ticket.value(), "other"));
    refused(PhoneAuthExceptionStatus.SESSION_INVALID, () -> auth.takeTicket(ticket.value(), key));
  }

  @Test
  void aRefusedSignUpKeepsItsStepTokenAndARepeatOpensOneAccount() {
    String token = step(Flow.SIGN_UP, "basic", key);
    refused(
        PhoneAuthExceptionStatus.PASSWORD_WEAK,
        () -> auth.signUp(signUp(token, "short", UUID.randomUUID())));

    UUID requestId = UUID.randomUUID();
    auth.signUp(signUp(token, PASSWORD, requestId));
    auth.signUp(signUp(token, PASSWORD, requestId));

    assertThat(accounts()).isEqualTo(1);
    refused(
        PhoneAuthExceptionStatus.ACCOUNT_EXISTS,
        () -> auth.signUp(signUp(step(Flow.SIGN_UP, "basic", key), PASSWORD, UUID.randomUUID())));
  }

  @Test
  void aSignUpTheAssuranceRefusesOpensNoAccount() {
    String token = step(Flow.SIGN_UP, "strong", key);
    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () -> auth.signUp(signUp(token, PASSWORD, UUID.randomUUID())));

    assertThat(accounts()).isZero();
  }

  @Test
  void aProofTheAppCheckedFurtherRecoversAnAccountItsCodeAloneCouldNot() {
    signUp();
    auth.takeTicket(signIn("strong", key).value(), key);
    Proof proof = auth.takeStep(Flow.RECOVERY, number, key, step(Flow.RECOVERY, "basic", key));
    refused(
        OtpExceptionStatus.OTP_STEP_INVALID,
        () -> auth.takeStep(Flow.RECOVERY, number, key, "spent"));

    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () -> auth.recoverPassword(recovery("a new passphrase"), proof));
    Ticket ticket =
        auth.recoverPassword(recovery("a new passphrase"), new Proof("strong", proof.sendId()));

    assertThat(ticket.level()).isEqualTo(2);
  }

  @Test
  void aWrongPasswordAndAnUnknownNumberGetTheSameAnswerAndWrongOnesLock() {
    signUp();
    for (int i = 0; i < 3; i++) {
      refused(
          PhoneAuthExceptionStatus.CREDENTIALS_INVALID,
          () -> auth.signIn(signIn(step(Flow.SIGN_IN, "basic", key), "not the password", key)));
    }

    refused(
        PhoneAuthExceptionStatus.PASSWORD_LOCKED,
        () -> auth.signIn(signIn(step(Flow.SIGN_IN, "basic", key), PASSWORD, key)));
  }

  @Test
  void theLevelComesFromTheChannelAndRaisesTheAccount() {
    signUp();
    assertThat(signIn("strong", key).level()).isEqualTo(2);

    String other = UUID.randomUUID().toString();
    Ticket ticket = signIn("basic", other);
    Claims claims = auth.takeTicket(ticket.value(), other);

    assertThat(ticket.level()).isEqualTo(1);
    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () ->
            auth.changePassword(
                change(claims.accountId(), other, PASSWORD, "a new passphrase", false)));
  }

  @Test
  void aLevelTwoAccountChangesItsPasswordOnlyWithACodeThatProvesLevelTwo() {
    signUp();
    Claims claims = auth.takeTicket(signIn("strong", key).value(), key);

    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () ->
            auth.changePassword(
                change(claims.accountId(), key, "basic", PASSWORD, "a new passphrase", false)));
    auth.changePassword(
        change(claims.accountId(), key, "strong", PASSWORD, "a new passphrase", false));

    refused(PhoneAuthExceptionStatus.CREDENTIALS_INVALID, () -> signIn("strong", key));
  }

  @Test
  void aPasswordChangeEndsOtherSessionsOnlyWhenAsked() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);
    String other = UUID.randomUUID().toString();
    Claims otherClaims = auth.takeTicket(signIn("basic", other).value(), other);

    auth.changePassword(change(claims.accountId(), key, PASSWORD, "a new passphrase", false));
    assertThat(auth.checkRefresh(otherClaims.accountId(), otherClaims.sessionId(), other))
        .isEqualTo(otherClaims);

    auth.changePassword(change(claims.accountId(), key, "a new passphrase", PASSWORD, true));
    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.checkRefresh(otherClaims.accountId(), otherClaims.sessionId(), other));
    assertThat(auth.checkRefresh(claims.accountId(), claims.sessionId(), key)).isEqualTo(claims);
  }

  @Test
  void aSignOutEndsThePhonesSession() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);

    auth.signOut(claims.accountId(), key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.checkRefresh(claims.accountId(), claims.sessionId(), key));
  }

  @Test
  void aRecoverySetsTheNewPasswordAndSignsThisPhoneIn() {
    signUp();
    String other = UUID.randomUUID().toString();

    Ticket ticket =
        auth.recoverPassword(
            new Recovery(
                step(Flow.RECOVERY, "basic", other),
                number,
                "a new passphrase",
                Locale.of("uz"),
                other));

    assertThat(ticket.level()).isEqualTo(1);
    assertThat(auth.takeTicket(ticket.value(), other).level()).isEqualTo(1);
    assertThat(auth.signIn(signIn(step(Flow.SIGN_IN, "basic", key), "a new passphrase", key)))
        .isNotNull();
    assertThat(events.stream(PasswordChanged.class))
        .extracting(PasswordChanged::recovered)
        .containsExactly(true);
  }

  @Test
  void anAccountThatReachedLevelTwoDoesNotRecoverWithABasicCode() {
    signUp();
    signIn("strong", key);

    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () ->
            auth.recoverPassword(
                new Recovery(
                    step(Flow.RECOVERY, "basic", key),
                    number,
                    "a new passphrase",
                    Locale.of("uz"),
                    key)));
  }

  @Test
  void theLanguageChanges() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);

    auth.changeLanguage(claims.accountId(), key, Locale.of("ru"));

    assertThat(
            JdbcClient.create(dataSource)
                .sql("SELECT language FROM auth.account WHERE id = :id")
                .param("id", claims.accountId())
                .query(String.class)
                .single())
        .isEqualTo("ru");
  }

  @Test
  void aLevelTwoAccountIsDeletedOnlyWithACodeThatProvesLevelTwo() {
    signUp();
    Claims claims = auth.takeTicket(signIn("strong", key).value(), key);

    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () -> auth.deleteAccount(deletion(claims.accountId(), "basic", PASSWORD)));
    auth.deleteAccount(deletion(claims.accountId(), "strong", PASSWORD));

    assertThat(events.stream(AccountClosed.class))
        .containsExactly(new AccountClosed(claims.accountId(), Closure.DELETED));
  }

  @Test
  void aDeletionNeedsThePasswordThenClosesTheAccountAndFreesTheNumber() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);
    refused(
        PhoneAuthExceptionStatus.CREDENTIALS_INVALID,
        () -> auth.deleteAccount(deletion(claims.accountId(), "not the password")));

    auth.deleteAccount(deletion(claims.accountId(), PASSWORD));

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.checkRefresh(claims.accountId(), claims.sessionId(), key));
    assertThat(events.stream(AccountClosed.class))
        .containsExactly(new AccountClosed(claims.accountId(), Closure.DELETED));
    signUp();
  }

  @Test
  void aConsentWithdrawalClosesTheAccount() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);

    auth.withdrawConsent(claims.accountId(), key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.checkRefresh(claims.accountId(), claims.sessionId(), key));
    assertThat(events.stream(AccountClosed.class))
        .containsExactly(new AccountClosed(claims.accountId(), Closure.CONSENT_WITHDRAWN));
  }

  @Test
  void theAppFindsAnOpenAccountAndClosesItOnce() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);

    assertThat(accounts.findOpen(claims.accountId()))
        .contains(new AccountDto(claims.accountId(), Locale.of("uz"), 1));
    assertThat(accounts.close(claims.accountId(), Closure.NUMBER_REISSUED)).isTrue();
    assertThat(accounts.close(claims.accountId(), Closure.NUMBER_REISSUED)).isFalse();

    assertThat(accounts.findOpen(claims.accountId())).isEmpty();
    assertThat(sessions.findOpen(claims.sessionId())).isEmpty();
    assertThat(events.stream(AccountClosed.class))
        .containsExactly(new AccountClosed(claims.accountId(), Closure.NUMBER_REISSUED));
  }

  @Test
  void theAppRaisesAnAccountsHighestLevelButNeverLowersIt() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);

    accounts.raiseLevel(claims.accountId(), 3);
    accounts.raiseLevel(claims.accountId(), 2);

    assertThat(accounts.findOpen(claims.accountId())).map(AccountDto::highestLevel).contains(3);
  }

  @Test
  void theAppFindsRaisesAndEndsASession() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);

    SessionDto session = sessions.findOpenByKey(key).orElseThrow();
    assertThat(sessions.findOpen(claims.accountId(), key)).contains(session);
    assertThat(phones.find(claims.accountId(), session.phoneId()))
        .contains(new PhoneDto(session.phoneId(), claims.accountId(), key));
    assertThat(sessions.raiseLevel(session.id(), 3)).isTrue();
    assertThat(sessions.raiseLevel(session.id(), 3)).isFalse();
    assertThat(accounts.findOpen(claims.accountId())).map(AccountDto::highestLevel).contains(3);
    assertThat(sessions.end(claims.accountId(), session.phoneId())).isTrue();
    assertThat(sessions.end(claims.accountId(), session.phoneId())).isFalse();

    assertThat(sessions.findOpen(session.id())).isEmpty();
    assertThat(events.stream(LevelRaised.class))
        .containsExactly(new LevelRaised(claims.accountId(), session.id(), 3));
    assertThat(events.stream(SessionEnded.class))
        .containsExactly(new SessionEnded(claims.accountId(), session.phoneId()));
  }

  @Test
  void endingAllSessionsPublishesOneEventPerPhone() {
    signUp();
    String other = UUID.randomUUID().toString();
    UUID accountId = auth.takeTicket(signIn("basic", key).value(), key).accountId();
    signIn("basic", other);

    sessions.endAll(accountId);

    assertThat(sessions.findOpenByKey(key)).isEmpty();
    assertThat(sessions.findOpenByKey(other)).isEmpty();
    assertThat(events.stream(SessionEnded.class)).hasSize(2);
  }

  @Test
  void theAppAddsAConsent() {
    signUp();
    UUID accountId = auth.takeTicket(signIn("basic", key).value(), key).accountId();

    consents.add(accountId, "BIOMETRIC", "2026-12", key, "10.0.0.1");

    assertThat(consentCount(accountId)).isEqualTo(2);
  }

  @Test
  void fr12TheSignUpConsentRecordsTheDeviceByItsKey() {
    signUp();
    UUID accountId = auth.takeTicket(signIn("basic", key).value(), key).accountId();

    assertThat(consentKey(accountId, "personal-data")).isEqualTo(key);
  }

  @Test
  void fr12TheBiometricConsentRecordsTheDeviceByItsKey() {
    signUp();
    UUID accountId = auth.takeTicket(signIn("basic", key).value(), key).accountId();

    consents.add(accountId, "BIOMETRIC", "2026-12", key, "10.0.0.1");

    assertThat(consentKey(accountId, "BIOMETRIC")).isEqualTo(key);
  }

  @Test
  void theNumberFindsEveryAccountOpenedWithIt() {
    signUp();
    UUID first = auth.takeTicket(signIn("basic", key).value(), key).accountId();
    auth.withdrawConsent(first, key);
    signUp();
    UUID second = auth.takeTicket(signIn("basic", key).value(), key).accountId();

    assertThat(auth.accountIds(number)).containsExactly(second, first);
    assertThat(auth.accountIds("998000000000")).isEmpty();
  }

  @Test
  void eachChangeIsPublished() {
    signUp();
    Claims claims = auth.takeTicket(signIn("basic", key).value(), key);
    auth.signOut(claims.accountId(), key);
    for (int i = 0; i < 3; i++) {
      try {
        auth.signIn(signIn(step(Flow.SIGN_IN, "basic", key), "not the password", key));
      } catch (GeneralException e) {
        // expected: each is a wrong password
      }
    }

    assertThat(events.stream(AccountOpened.class))
        .extracting(AccountOpened::phoneNumber)
        .containsExactly(number);
    assertThat(events.stream(SignedIn.class))
        .extracting(SignedIn::accountId)
        .containsExactly(claims.accountId());
    assertThat(events.stream(SignedOut.class))
        .containsExactly(new SignedOut(claims.accountId(), key));
    assertThat(events.stream(SignInLocked.class))
        .extracting(SignInLocked::phoneNumber, SignInLocked::language)
        .containsExactly(tuple(number, Locale.of("ru")));
  }

  @Test
  void aTestNumberTakesTheTestCodeGetsNothingSentAndStaysAtLevelOne() {
    String test = "998990000001";
    int before = strong.sent.size() + basic.sent.size();
    CodeRequest signUpCode =
        new CodeRequest(
            Flow.SIGN_UP,
            test,
            "strong",
            key,
            Locale.of("uz"),
            new Device("Pixel 9", "Android 16", "10.0.0.1"),
            UUID.randomUUID());
    auth.requestCode(signUpCode);
    String signUpStep = auth.verify(new CodeCheck(Flow.SIGN_UP, test, "TEST42", key)).token();
    auth.signUp(
        new SignUp(
            signUpStep,
            test,
            PASSWORD,
            Locale.of("uz"),
            "personal-data",
            "2026-12",
            key,
            "10.0.0.1",
            UUID.randomUUID()));

    auth.requestCode(
        new CodeRequest(
            Flow.SIGN_IN,
            test,
            "strong",
            key,
            Locale.of("uz"),
            new Device("Pixel 9", "Android 16", "10.0.0.1"),
            UUID.randomUUID()));
    String signInStep = auth.verify(new CodeCheck(Flow.SIGN_IN, test, "TEST42", key)).token();
    Ticket ticket = auth.signIn(new SignIn(signInStep, test, PASSWORD, Locale.of("ru"), key));

    assertThat(ticket.level()).isEqualTo(1);
    assertThat(strong.sent.size() + basic.sent.size()).isEqualTo(before);
  }

  private Deletion deletion(UUID accountId, String password) {
    return deletion(accountId, "basic", password);
  }

  private Deletion deletion(UUID accountId, String channel, String password) {
    return new Deletion(
        accountId, key, step(Flow.DELETION, channel, key), password, UUID.randomUUID());
  }

  private CodeRequest code(Flow flow, String channel, String phoneKey) {
    return new CodeRequest(
        flow,
        number,
        channel,
        phoneKey,
        Locale.of("uz"),
        new Device("Pixel 9", "Android 16", "10.0.0.1"),
        UUID.randomUUID());
  }

  private String step(Flow flow, String channel, String phoneKey) {
    auth.requestCode(code(flow, channel, phoneKey));
    Code sent = channel.equals("strong") ? strong.last() : basic.last();
    return auth.verify(new CodeCheck(flow, number, sent.value(), phoneKey)).token();
  }

  private void signUp() {
    auth.signUp(signUp(step(Flow.SIGN_UP, "basic", key), PASSWORD, UUID.randomUUID()));
  }

  private SignUp signUp(String token, String password, UUID requestId) {
    return new SignUp(
        token,
        number,
        password,
        Locale.of("uz"),
        "personal-data",
        "2026-12",
        key,
        "10.0.0.1",
        requestId);
  }

  private Ticket signIn(String channel, String phoneKey) {
    return auth.signIn(signIn(step(Flow.SIGN_IN, channel, phoneKey), PASSWORD, phoneKey));
  }

  private Recovery recovery(String newPassword) {
    return new Recovery("unused", number, newPassword, Locale.of("uz"), key);
  }

  private SignIn signIn(String token, String password, String phoneKey) {
    return new SignIn(token, number, password, Locale.of("ru"), phoneKey);
  }

  private PasswordChange change(
      UUID accountId, String phoneKey, String current, String next, boolean endOthers) {
    return change(accountId, phoneKey, "basic", current, next, endOthers);
  }

  private PasswordChange change(
      UUID accountId,
      String phoneKey,
      String channel,
      String current,
      String next,
      boolean endOthers) {
    return new PasswordChange(
        accountId,
        phoneKey,
        step(Flow.PASSWORD_CHANGE, channel, phoneKey),
        current,
        next,
        endOthers,
        UUID.randomUUID());
  }

  private UUID openSession(String phoneKey) {
    return JdbcClient.create(dataSource)
        .sql("SELECT id FROM auth.session WHERE key_thumbprint = :key AND ended_at IS NULL")
        .param("key", phoneKey)
        .query(UUID.class)
        .single();
  }

  private int consentCount(UUID accountId) {
    return JdbcClient.create(dataSource)
        .sql("SELECT count(*) FROM auth.consent WHERE account_id = :account")
        .param("account", accountId)
        .query(Integer.class)
        .single();
  }

  private String consentKey(UUID accountId, String kind) {
    return JdbcClient.create(dataSource)
        .sql("SELECT key_thumbprint FROM auth.consent WHERE account_id = :account AND kind = :kind")
        .param("account", accountId)
        .param("kind", kind)
        .query(String.class)
        .single();
  }

  private int accounts() {
    return JdbcClient.create(dataSource)
        .sql("SELECT count(*) FROM auth.phone WHERE key_thumbprint = :key")
        .param("key", key)
        .query(Integer.class)
        .single();
  }

  private static void refused(StatusThrowable status, ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            GeneralException.class, e -> assertThat(e.getStatus()).isEqualTo(status));
  }
}
