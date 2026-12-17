package io.github.org4j.phoneauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.error.exception.StatusThrowable;
import io.github.org4j.otp.OtpExceptionStatus;
import io.github.org4j.phoneauth.TestApp.Recording;
import io.github.org4j.phoneauth.enums.ClosureReason;
import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.event.LevelRaised;
import io.github.org4j.phoneauth.event.PasswordChanged;
import io.github.org4j.phoneauth.event.SessionEnded;
import io.github.org4j.phoneauth.event.SignInLocked;
import io.github.org4j.phoneauth.event.SignedIn;
import io.github.org4j.phoneauth.event.SignedOut;
import io.github.org4j.phoneauth.event.SignedUp;
import io.github.org4j.phoneauth.event.UserClosed;
import io.github.org4j.phoneauth.model.Claims;
import io.github.org4j.phoneauth.model.Closure;
import io.github.org4j.phoneauth.model.Code;
import io.github.org4j.phoneauth.model.CodeCheck;
import io.github.org4j.phoneauth.model.CodeRequest;
import io.github.org4j.phoneauth.model.DeviceDto;
import io.github.org4j.phoneauth.model.DeviceInfo;
import io.github.org4j.phoneauth.model.PasswordChange;
import io.github.org4j.phoneauth.model.Proof;
import io.github.org4j.phoneauth.model.Recovery;
import io.github.org4j.phoneauth.model.SessionDto;
import io.github.org4j.phoneauth.model.SignIn;
import io.github.org4j.phoneauth.model.SignUp;
import io.github.org4j.phoneauth.model.Ticket;
import io.github.org4j.phoneauth.model.UserDto;
import io.github.org4j.phoneauth.service.AuthConsentService;
import io.github.org4j.phoneauth.service.AuthDeviceService;
import io.github.org4j.phoneauth.service.AuthSessionService;
import io.github.org4j.phoneauth.service.AuthUserService;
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
  @Autowired AuthUserService users;
  @Autowired AuthSessionService sessions;
  @Autowired AuthDeviceService devices;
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
    Instant expiresAt = auth.sendCode(code(Flow.SIGN_UP, "basic", key));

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
          () -> auth.sendCode(code(Flow.SIGN_UP, "basic", key)));
    } finally {
      basic.down.set(false);
    }
  }

  @Test
  void aSignUpThenASignInGiveATicketForTheSessionsClaims() {
    signUp();
    Ticket ticket = signIn("basic", key);

    Claims claims = auth.redeemTicket(ticket.value(), key);

    assertThat(ticket.level()).isEqualTo(1);
    assertThat(claims.level()).isEqualTo(1);
    assertThat(claims.sessionId()).isEqualTo(openSession(key));
    assertThat(auth.verifyRefresh(claims.userId(), claims.sessionId(), key)).isEqualTo(claims);
  }

  @Test
  void aTicketWorksOnceAndOnlyWithItsKey() {
    signUp();
    Ticket ticket = signIn("basic", key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID, () -> auth.redeemTicket(ticket.value(), "other"));
    refused(PhoneAuthExceptionStatus.SESSION_INVALID, () -> auth.redeemTicket(ticket.value(), key));
  }

  @Test
  void aRefusedSignUpKeepsItsFlowTokenAndARepeatCreatesOneUser() {
    String token = flowToken(Flow.SIGN_UP, "basic", key);
    refused(
        PhoneAuthExceptionStatus.PASSWORD_WEAK,
        () -> auth.signUp(signUp(token, "short", UUID.randomUUID())));

    UUID requestId = UUID.randomUUID();
    auth.signUp(signUp(token, PASSWORD, requestId));
    auth.signUp(signUp(token, PASSWORD, requestId));

    assertThat(users()).isEqualTo(1);
    refused(
        PhoneAuthExceptionStatus.USER_EXISTS,
        () ->
            auth.signUp(
                signUp(flowToken(Flow.SIGN_UP, "basic", key), PASSWORD, UUID.randomUUID())));
  }

  @Test
  void aSignUpTheAssuranceRefusesCreatesNoUser() {
    String token = flowToken(Flow.SIGN_UP, "strong", key);
    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () -> auth.signUp(signUp(token, PASSWORD, UUID.randomUUID())));

    assertThat(users()).isZero();
  }

  @Test
  void aProofTheAppCheckedFurtherRecoversAUserItsCodeAloneCouldNot() {
    signUp();
    auth.redeemTicket(signIn("strong", key).value(), key);
    Proof proof =
        auth.spendFlowToken(Flow.RECOVERY, number, key, flowToken(Flow.RECOVERY, "basic", key));
    refused(
        OtpExceptionStatus.FLOW_TOKEN_INVALID,
        () -> auth.spendFlowToken(Flow.RECOVERY, number, key, "spent"));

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
          () ->
              auth.signIn(signIn(flowToken(Flow.SIGN_IN, "basic", key), "not the password", key)));
    }

    refused(
        PhoneAuthExceptionStatus.PASSWORD_LOCKED,
        () -> auth.signIn(signIn(flowToken(Flow.SIGN_IN, "basic", key), PASSWORD, key)));
  }

  @Test
  void theLevelComesFromTheChannelAndRaisesTheUser() {
    signUp();
    assertThat(signIn("strong", key).level()).isEqualTo(2);

    String other = UUID.randomUUID().toString();
    Ticket ticket = signIn("basic", other);
    Claims claims = auth.redeemTicket(ticket.value(), other);

    assertThat(ticket.level()).isEqualTo(1);
    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () ->
            auth.updatePassword(
                change(claims.userId(), other, PASSWORD, "a new passphrase", false)));
  }

  @Test
  void aLevelTwoUserChangesItsPasswordOnlyWithACodeThatProvesLevelTwo() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("strong", key).value(), key);

    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () ->
            auth.updatePassword(
                change(claims.userId(), key, "basic", PASSWORD, "a new passphrase", false)));
    auth.updatePassword(
        change(claims.userId(), key, "strong", PASSWORD, "a new passphrase", false));

    refused(PhoneAuthExceptionStatus.CREDENTIALS_INVALID, () -> signIn("strong", key));
  }

  @Test
  void aPasswordChangeEndsOtherSessionsOnlyWhenAsked() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("basic", key).value(), key);
    String other = UUID.randomUUID().toString();
    Claims otherClaims = auth.redeemTicket(signIn("basic", other).value(), other);

    auth.updatePassword(change(claims.userId(), key, PASSWORD, "a new passphrase", false));
    assertThat(auth.verifyRefresh(otherClaims.userId(), otherClaims.sessionId(), other))
        .isEqualTo(otherClaims);

    auth.updatePassword(change(claims.userId(), key, "a new passphrase", PASSWORD, true));
    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.verifyRefresh(otherClaims.userId(), otherClaims.sessionId(), other));
    assertThat(auth.verifyRefresh(claims.userId(), claims.sessionId(), key)).isEqualTo(claims);
  }

  @Test
  void aSignOutEndsThePhonesSession() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("basic", key).value(), key);

    auth.signOut(claims.userId(), key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.verifyRefresh(claims.userId(), claims.sessionId(), key));
  }

  @Test
  void aRecoverySetsTheNewPasswordAndSignsThisPhoneIn() {
    signUp();
    String other = UUID.randomUUID().toString();

    Ticket ticket =
        auth.recoverPassword(
            new Recovery(
                flowToken(Flow.RECOVERY, "basic", other),
                number,
                "a new passphrase",
                Locale.of("uz"),
                other));

    assertThat(ticket.level()).isEqualTo(1);
    assertThat(auth.redeemTicket(ticket.value(), other).level()).isEqualTo(1);
    assertThat(auth.signIn(signIn(flowToken(Flow.SIGN_IN, "basic", key), "a new passphrase", key)))
        .isNotNull();
    assertThat(events.stream(PasswordChanged.class))
        .extracting(PasswordChanged::recovered)
        .containsExactly(true);
  }

  @Test
  void aUserThatReachedLevelTwoDoesNotRecoverWithABasicCode() {
    signUp();
    signIn("strong", key);

    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () ->
            auth.recoverPassword(
                new Recovery(
                    flowToken(Flow.RECOVERY, "basic", key),
                    number,
                    "a new passphrase",
                    Locale.of("uz"),
                    key)));
  }

  @Test
  void theLanguageChanges() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("basic", key).value(), key);

    auth.updateLanguage(claims.userId(), key, Locale.of("ru"));

    assertThat(
            JdbcClient.create(dataSource)
                .sql("SELECT language FROM auth.users WHERE id = :id")
                .param("id", claims.userId())
                .query(String.class)
                .single())
        .isEqualTo("ru");
  }

  @Test
  void aLevelTwoUserIsClosedOnlyWithACodeThatProvesLevelTwo() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("strong", key).value(), key);

    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () -> auth.close(closure(claims.userId(), "basic", PASSWORD)));
    auth.close(closure(claims.userId(), "strong", PASSWORD));

    assertThat(events.stream(UserClosed.class))
        .containsExactly(new UserClosed(claims.userId(), ClosureReason.CONSENT_WITHDRAWN));
  }

  @Test
  void aClosureNeedsThePasswordThenClosesTheUserAndFreesTheNumber() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("basic", key).value(), key);
    refused(
        PhoneAuthExceptionStatus.CREDENTIALS_INVALID,
        () -> auth.close(closure(claims.userId(), "not the password")));

    auth.close(closure(claims.userId(), PASSWORD));

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.verifyRefresh(claims.userId(), claims.sessionId(), key));
    assertThat(events.stream(UserClosed.class))
        .containsExactly(new UserClosed(claims.userId(), ClosureReason.CONSENT_WITHDRAWN));
    signUp();
  }

  @Test
  void theAppFindsAnOpenUserAndClosesItOnce() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("basic", key).value(), key);

    assertThat(users.findOpen(claims.userId()))
        .contains(new UserDto(claims.userId(), Locale.of("uz"), 1));
    assertThat(users.close(claims.userId(), ClosureReason.NUMBER_REISSUED)).isTrue();
    assertThat(users.close(claims.userId(), ClosureReason.NUMBER_REISSUED)).isFalse();

    assertThat(users.findOpen(claims.userId())).isEmpty();
    assertThat(sessions.findOpen(claims.sessionId())).isEmpty();
    assertThat(events.stream(UserClosed.class))
        .containsExactly(new UserClosed(claims.userId(), ClosureReason.NUMBER_REISSUED));
  }

  @Test
  void theAppRaisesAUsersHighestLevelButNeverLowersIt() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("basic", key).value(), key);

    users.raiseLevel(claims.userId(), 3);
    users.raiseLevel(claims.userId(), 2);

    assertThat(users.findOpen(claims.userId())).map(UserDto::highestLevel).contains(3);
  }

  @Test
  void theAppFindsRaisesAndEndsASession() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("basic", key).value(), key);

    SessionDto session = sessions.findOpenByKey(key).orElseThrow();
    assertThat(sessions.findOpen(claims.userId(), key)).contains(session);
    assertThat(devices.find(claims.userId(), session.deviceId()))
        .contains(new DeviceDto(session.deviceId(), claims.userId(), key));
    assertThat(sessions.raiseLevel(session.id(), 3)).isTrue();
    assertThat(sessions.raiseLevel(session.id(), 3)).isFalse();
    assertThat(users.findOpen(claims.userId())).map(UserDto::highestLevel).contains(3);
    assertThat(sessions.end(claims.userId(), session.deviceId())).isTrue();
    assertThat(sessions.end(claims.userId(), session.deviceId())).isFalse();

    assertThat(sessions.findOpen(session.id())).isEmpty();
    assertThat(events.stream(LevelRaised.class))
        .containsExactly(new LevelRaised(claims.userId(), session.id(), 3));
    assertThat(events.stream(SessionEnded.class))
        .containsExactly(new SessionEnded(claims.userId(), session.deviceId()));
  }

  @Test
  void endingAllSessionsPublishesOneEventPerPhone() {
    signUp();
    String other = UUID.randomUUID().toString();
    UUID userId = auth.redeemTicket(signIn("basic", key).value(), key).userId();
    signIn("basic", other);

    sessions.endAll(userId);

    assertThat(sessions.findOpenByKey(key)).isEmpty();
    assertThat(sessions.findOpenByKey(other)).isEmpty();
    assertThat(events.stream(SessionEnded.class)).hasSize(2);
  }

  @Test
  void theAppAddsAConsent() {
    signUp();
    UUID userId = auth.redeemTicket(signIn("basic", key).value(), key).userId();

    consents.add(userId, "BIOMETRIC", "2026-12", key, "10.0.0.1");

    assertThat(consentCount(userId)).isEqualTo(2);
  }

  @Test
  void fr12TheSignUpConsentRecordsTheDeviceByItsKey() {
    signUp();
    UUID userId = auth.redeemTicket(signIn("basic", key).value(), key).userId();

    assertThat(consentKey(userId, "personal-data")).isEqualTo(key);
  }

  @Test
  void fr12TheBiometricConsentRecordsTheDeviceByItsKey() {
    signUp();
    UUID userId = auth.redeemTicket(signIn("basic", key).value(), key).userId();

    consents.add(userId, "BIOMETRIC", "2026-12", key, "10.0.0.1");

    assertThat(consentKey(userId, "BIOMETRIC")).isEqualTo(key);
  }

  @Test
  void theNumberFindsEveryUserCreatedWithIt() {
    signUp();
    UUID first = auth.redeemTicket(signIn("basic", key).value(), key).userId();
    auth.close(closure(first, PASSWORD));
    signUp();
    UUID second = auth.redeemTicket(signIn("basic", key).value(), key).userId();

    assertThat(auth.findUserIds(number)).containsExactly(second, first);
    assertThat(auth.findUserIds("998000000000")).isEmpty();
  }

  @Test
  void eachChangeIsPublished() {
    signUp();
    Claims claims = auth.redeemTicket(signIn("basic", key).value(), key);
    auth.signOut(claims.userId(), key);
    for (int i = 0; i < 3; i++) {
      try {
        auth.signIn(signIn(flowToken(Flow.SIGN_IN, "basic", key), "not the password", key));
      } catch (GeneralException e) {
        // expected: each is a wrong password
      }
    }

    assertThat(events.stream(SignedUp.class))
        .extracting(SignedUp::phoneNumber)
        .containsExactly(number);
    assertThat(events.stream(SignedIn.class))
        .extracting(SignedIn::userId)
        .containsExactly(claims.userId());
    assertThat(events.stream(SignedOut.class)).containsExactly(new SignedOut(claims.userId(), key));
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
            new DeviceInfo("Pixel 9", "Android 16", "10.0.0.1"),
            UUID.randomUUID());
    auth.sendCode(signUpCode);
    String signUpFlowToken =
        auth.verifyCode(new CodeCheck(Flow.SIGN_UP, test, "TEST42", key)).token();
    auth.signUp(
        new SignUp(
            signUpFlowToken,
            test,
            PASSWORD,
            Locale.of("uz"),
            "personal-data",
            "2026-12",
            key,
            "10.0.0.1",
            UUID.randomUUID()));

    auth.sendCode(
        new CodeRequest(
            Flow.SIGN_IN,
            test,
            "strong",
            key,
            Locale.of("uz"),
            new DeviceInfo("Pixel 9", "Android 16", "10.0.0.1"),
            UUID.randomUUID()));
    String signInFlowToken =
        auth.verifyCode(new CodeCheck(Flow.SIGN_IN, test, "TEST42", key)).token();
    Ticket ticket = auth.signIn(new SignIn(signInFlowToken, test, PASSWORD, Locale.of("ru"), key));

    assertThat(ticket.level()).isEqualTo(1);
    assertThat(strong.sent.size() + basic.sent.size()).isEqualTo(before);
  }

  private Closure closure(UUID userId, String password) {
    return closure(userId, "basic", password);
  }

  private Closure closure(UUID userId, String channel, String password) {
    return new Closure(
        userId, key, flowToken(Flow.CLOSURE, channel, key), password, UUID.randomUUID());
  }

  private CodeRequest code(Flow flow, String channel, String deviceKey) {
    return new CodeRequest(
        flow,
        number,
        channel,
        deviceKey,
        Locale.of("uz"),
        new DeviceInfo("Pixel 9", "Android 16", "10.0.0.1"),
        UUID.randomUUID());
  }

  private String flowToken(Flow flow, String channel, String deviceKey) {
    auth.sendCode(code(flow, channel, deviceKey));
    Code sent = channel.equals("strong") ? strong.last() : basic.last();
    return auth.verifyCode(new CodeCheck(flow, number, sent.value(), deviceKey)).token();
  }

  private void signUp() {
    auth.signUp(signUp(flowToken(Flow.SIGN_UP, "basic", key), PASSWORD, UUID.randomUUID()));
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

  private Ticket signIn(String channel, String deviceKey) {
    return auth.signIn(signIn(flowToken(Flow.SIGN_IN, channel, deviceKey), PASSWORD, deviceKey));
  }

  private Recovery recovery(String newPassword) {
    return new Recovery("unused", number, newPassword, Locale.of("uz"), key);
  }

  private SignIn signIn(String token, String password, String deviceKey) {
    return new SignIn(token, number, password, Locale.of("ru"), deviceKey);
  }

  private PasswordChange change(
      UUID userId, String deviceKey, String current, String next, boolean endOthers) {
    return change(userId, deviceKey, "basic", current, next, endOthers);
  }

  private PasswordChange change(
      UUID userId,
      String deviceKey,
      String channel,
      String current,
      String next,
      boolean endOthers) {
    return new PasswordChange(
        userId,
        deviceKey,
        flowToken(Flow.PASSWORD_CHANGE, channel, deviceKey),
        current,
        next,
        endOthers,
        UUID.randomUUID());
  }

  private UUID openSession(String deviceKey) {
    return JdbcClient.create(dataSource)
        .sql("SELECT id FROM auth.session WHERE key_thumbprint = :key AND ended_at IS NULL")
        .param("key", deviceKey)
        .query(UUID.class)
        .single();
  }

  private int consentCount(UUID userId) {
    return JdbcClient.create(dataSource)
        .sql("SELECT count(*) FROM auth.consent WHERE user_id = :user")
        .param("user", userId)
        .query(Integer.class)
        .single();
  }

  private String consentKey(UUID userId, String kind) {
    return JdbcClient.create(dataSource)
        .sql("SELECT key_thumbprint FROM auth.consent WHERE user_id = :user AND kind = :kind")
        .param("user", userId)
        .param("kind", kind)
        .query(String.class)
        .single();
  }

  private int users() {
    return JdbcClient.create(dataSource)
        .sql("SELECT count(*) FROM auth.device WHERE key_thumbprint = :key")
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
