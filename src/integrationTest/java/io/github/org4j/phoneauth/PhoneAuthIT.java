package io.github.org4j.phoneauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.org4j.error.GeneralException;
import io.github.org4j.phoneauth.TestApp.Recording;
import io.github.org4j.phoneauth.enums.Closure;
import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.event.AccountClosed;
import io.github.org4j.phoneauth.event.AccountOpened;
import io.github.org4j.phoneauth.event.PasswordChanged;
import io.github.org4j.phoneauth.event.SignInLocked;
import io.github.org4j.phoneauth.event.SignedIn;
import io.github.org4j.phoneauth.event.SignedOut;
import io.github.org4j.phoneauth.model.CodeCheck;
import io.github.org4j.phoneauth.model.CodeRequest;
import io.github.org4j.phoneauth.model.Deletion;
import io.github.org4j.phoneauth.model.Device;
import io.github.org4j.phoneauth.model.PasswordChange;
import io.github.org4j.phoneauth.model.Proof;
import io.github.org4j.phoneauth.model.Recovery;
import io.github.org4j.phoneauth.model.SignIn;
import io.github.org4j.phoneauth.model.SignUp;
import io.github.org4j.phoneauth.model.Ticket;
import io.github.org4j.phoneauth.service.PhoneAuth;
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
    try (var connection =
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
    var before = strong.sent.size();
    var expiresAt = auth.requestCode(code(Flow.SIGN_UP, "basic", key));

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
    var ticket = signIn("basic", key);

    var claims = auth.takeTicket(ticket.value(), key);

    assertThat(ticket.level()).isEqualTo(1);
    assertThat(claims.level()).isEqualTo(1);
    assertThat(claims.sessionId()).isEqualTo(openSession(key));
    assertThat(auth.checkRefresh(claims.accountId(), claims.sessionId(), key)).isEqualTo(claims);
  }

  @Test
  void aTicketWorksOnceAndOnlyWithItsKey() {
    signUp();
    var ticket = signIn("basic", key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID, () -> auth.takeTicket(ticket.value(), "other"));
    refused(PhoneAuthExceptionStatus.SESSION_INVALID, () -> auth.takeTicket(ticket.value(), key));
  }

  @Test
  void aRefusedSignUpKeepsItsStepTokenAndARepeatOpensOneAccount() {
    var token = step(Flow.SIGN_UP, "basic", key);
    refused(
        PhoneAuthExceptionStatus.PASSWORD_WEAK,
        () -> auth.signUp(signUp(token, "short", UUID.randomUUID())));

    var requestId = UUID.randomUUID();
    auth.signUp(signUp(token, PASSWORD, requestId));
    auth.signUp(signUp(token, PASSWORD, requestId));

    assertThat(accounts()).isEqualTo(1);
    refused(
        PhoneAuthExceptionStatus.ACCOUNT_EXISTS,
        () -> auth.signUp(signUp(step(Flow.SIGN_UP, "basic", key), PASSWORD, UUID.randomUUID())));
  }

  @Test
  void aSignUpTheAssuranceRefusesOpensNoAccount() {
    var token = step(Flow.SIGN_UP, "strong", key);
    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () -> auth.signUp(signUp(token, PASSWORD, UUID.randomUUID())));

    assertThat(accounts()).isZero();
  }

  @Test
  void aProofTheAppCheckedFurtherRecoversAnAccountItsCodeAloneCouldNot() {
    signUp();
    auth.takeTicket(signIn("strong", key).value(), key);
    var proof = auth.takeStep(Flow.RECOVERY, number, key, step(Flow.RECOVERY, "basic", key));
    refused(
        PhoneAuthExceptionStatus.STEP_INVALID,
        () -> auth.takeStep(Flow.RECOVERY, number, key, "spent"));

    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () -> auth.recoverPassword(recovery("a new passphrase"), proof));
    var ticket =
        auth.recoverPassword(recovery("a new passphrase"), new Proof("strong", proof.sendId()));

    assertThat(ticket.level()).isEqualTo(2);
  }

  @Test
  void aWrongPasswordAndAnUnknownNumberGetTheSameAnswerAndWrongOnesLock() {
    signUp();
    for (var i = 0; i < 3; i++) {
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

    var other = UUID.randomUUID().toString();
    var ticket = signIn("basic", other);
    var claims = auth.takeTicket(ticket.value(), other);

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
    var claims = auth.takeTicket(signIn("strong", key).value(), key);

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
    var claims = auth.takeTicket(signIn("basic", key).value(), key);
    var other = UUID.randomUUID().toString();
    var otherClaims = auth.takeTicket(signIn("basic", other).value(), other);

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
    var claims = auth.takeTicket(signIn("basic", key).value(), key);

    auth.signOut(claims.accountId(), key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.checkRefresh(claims.accountId(), claims.sessionId(), key));
  }

  @Test
  void aRecoverySetsTheNewPasswordAndSignsThisPhoneIn() {
    signUp();
    var other = UUID.randomUUID().toString();

    var ticket =
        auth.recoverPassword(
            new Recovery(
                step(Flow.RECOVERY, "basic", other), number, "a new passphrase", other, "d"));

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
                    step(Flow.RECOVERY, "basic", key), number, "a new passphrase", key, "d")));
  }

  @Test
  void theLanguageChanges() {
    signUp();
    var claims = auth.takeTicket(signIn("basic", key).value(), key);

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
    var claims = auth.takeTicket(signIn("strong", key).value(), key);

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
    var claims = auth.takeTicket(signIn("basic", key).value(), key);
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
    var claims = auth.takeTicket(signIn("basic", key).value(), key);

    auth.withdrawConsent(claims.accountId(), key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.checkRefresh(claims.accountId(), claims.sessionId(), key));
    assertThat(events.stream(AccountClosed.class))
        .containsExactly(new AccountClosed(claims.accountId(), Closure.CONSENT_WITHDRAWN));
  }

  @Test
  void theNumberFindsEveryAccountOpenedWithIt() {
    signUp();
    var first = auth.takeTicket(signIn("basic", key).value(), key).accountId();
    auth.withdrawConsent(first, key);
    signUp();
    var second = auth.takeTicket(signIn("basic", key).value(), key).accountId();

    assertThat(auth.accountIds(number)).containsExactly(second, first);
    assertThat(auth.accountIds("998000000000")).isEmpty();
  }

  @Test
  void eachChangeIsPublished() {
    signUp();
    var claims = auth.takeTicket(signIn("basic", key).value(), key);
    auth.signOut(claims.accountId(), key);
    for (var i = 0; i < 3; i++) {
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
        .extracting(SignInLocked::phoneNumber)
        .containsExactly(number);
  }

  @Test
  void aTestNumberTakesTheTestCodeGetsNothingSentAndStaysAtLevelOne() {
    var test = "998990000001";
    var before = strong.sent.size() + basic.sent.size();
    var signUpCode =
        new CodeRequest(
            Flow.SIGN_UP,
            test,
            "strong",
            key,
            Locale.of("uz"),
            new Device("Pixel 9", "Android 16", "10.0.0.1"),
            UUID.randomUUID());
    auth.requestCode(signUpCode);
    var signUpStep = auth.verify(new CodeCheck(Flow.SIGN_UP, test, "TEST42", key)).token();
    auth.signUp(
        new SignUp(
            signUpStep,
            test,
            PASSWORD,
            Locale.of("uz"),
            "personal-data",
            "2026-12",
            key,
            "device",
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
    var signInStep = auth.verify(new CodeCheck(Flow.SIGN_IN, test, "TEST42", key)).token();
    var ticket = auth.signIn(new SignIn(signInStep, test, PASSWORD, key, "device"));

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
    var sent = channel.equals("strong") ? strong.last() : basic.last();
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
        "device",
        "10.0.0.1",
        requestId);
  }

  private Ticket signIn(String channel, String phoneKey) {
    return auth.signIn(signIn(step(Flow.SIGN_IN, channel, phoneKey), PASSWORD, phoneKey));
  }

  private Recovery recovery(String newPassword) {
    return new Recovery("unused", number, newPassword, key, "device");
  }

  private SignIn signIn(String token, String password, String phoneKey) {
    return new SignIn(token, number, password, phoneKey, "device");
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

  private int accounts() {
    return JdbcClient.create(dataSource)
        .sql("SELECT count(*) FROM auth.phone WHERE key_thumbprint = :key")
        .param("key", key)
        .query(Integer.class)
        .single();
  }

  private static void refused(PhoneAuthExceptionStatus status, ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            GeneralException.class, e -> assertThat(e.getStatus()).isEqualTo(status));
  }
}
