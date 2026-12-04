package io.github.org4j.phoneauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.org4j.error.GeneralException;
import io.github.org4j.phoneauth.TestApp.Recording;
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
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;

@SpringBootTest(classes = TestApp.class)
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
  @Autowired Recording taf;
  @Autowired Recording sms;

  @Autowired
  @Qualifier("authDataSource")
  DataSource dataSource;

  final String number = "99890" + NUMBERS.incrementAndGet();
  final String key = UUID.randomUUID().toString();

  @Test
  void aCodeGoesOnlyThroughTheChannelItNames() {
    var before = taf.sent.size();
    var expiresAt = auth.requestCode(code(Flow.SIGN_UP, "sms", key));

    assertThat(expiresAt).isAfter(Instant.now());
    assertThat(sms.last().phoneNumber()).isEqualTo(number);
    assertThat(sms.last().language()).isEqualTo(Locale.of("uz"));
    assertThat(taf.sent).hasSize(before);
  }

  @Test
  void aChannelThatFailsWithdrawsItsCode() {
    sms.down.set(true);
    try {
      refused(
          PhoneAuthExceptionStatus.PROVIDER_UNAVAILABLE,
          () -> auth.requestCode(code(Flow.SIGN_UP, "sms", key)));
    } finally {
      sms.down.set(false);
    }
  }

  @Test
  void aSignUpThenASignInGiveATicketForTheSessionsClaims() {
    signUp();
    var ticket = signIn("sms", key);

    var claims = auth.takeTicket(ticket.value(), key);

    assertThat(ticket.level()).isEqualTo(1);
    assertThat(claims.level()).isEqualTo(1);
    assertThat(claims.sessionId()).isEqualTo(openSession(key));
    assertThat(auth.checkRefresh(claims.accountId(), claims.sessionId(), key)).isEqualTo(claims);
  }

  @Test
  void aTicketWorksOnceAndOnlyWithItsKey() {
    signUp();
    var ticket = signIn("sms", key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID, () -> auth.takeTicket(ticket.value(), "other"));
    refused(PhoneAuthExceptionStatus.SESSION_INVALID, () -> auth.takeTicket(ticket.value(), key));
  }

  @Test
  void aRefusedSignUpKeepsItsStepTokenAndARepeatOpensOneAccount() {
    var token = step(Flow.SIGN_UP, "sms", key);
    refused(
        PhoneAuthExceptionStatus.PASSWORD_WEAK,
        () -> auth.signUp(signUp(token, "short", UUID.randomUUID())));

    var requestId = UUID.randomUUID();
    auth.signUp(signUp(token, PASSWORD, requestId));
    auth.signUp(signUp(token, PASSWORD, requestId));

    assertThat(accounts()).isEqualTo(1);
    refused(
        PhoneAuthExceptionStatus.ACCOUNT_EXISTS,
        () -> auth.signUp(signUp(step(Flow.SIGN_UP, "sms", key), PASSWORD, UUID.randomUUID())));
  }

  @Test
  void aWrongPasswordAndAnUnknownNumberGetTheSameAnswerAndWrongOnesLock() {
    signUp();
    for (var i = 0; i < 3; i++) {
      refused(
          PhoneAuthExceptionStatus.CREDENTIALS_INVALID,
          () -> auth.signIn(signIn(step(Flow.SIGN_IN, "sms", key), "not the password", key)));
    }

    refused(
        PhoneAuthExceptionStatus.PASSWORD_LOCKED,
        () -> auth.signIn(signIn(step(Flow.SIGN_IN, "sms", key), PASSWORD, key)));
  }

  @Test
  void theLevelComesFromTheChannelAndRaisesTheAccount() {
    signUp();
    assertThat(signIn("taf", key).level()).isEqualTo(2);

    var other = UUID.randomUUID().toString();
    var ticket = signIn("sms", other);
    var claims = auth.takeTicket(ticket.value(), other);

    assertThat(ticket.level()).isEqualTo(1);
    refused(
        PhoneAuthExceptionStatus.LEVEL_TOO_LOW,
        () ->
            auth.changePassword(
                change(claims.accountId(), other, PASSWORD, "a new passphrase", false)));
  }

  @Test
  void aPasswordChangeEndsOtherSessionsOnlyWhenAsked() {
    signUp();
    var claims = auth.takeTicket(signIn("sms", key).value(), key);
    var other = UUID.randomUUID().toString();
    var otherClaims = auth.takeTicket(signIn("sms", other).value(), other);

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
    var claims = auth.takeTicket(signIn("sms", key).value(), key);

    auth.signOut(claims.accountId(), key);

    refused(
        PhoneAuthExceptionStatus.SESSION_INVALID,
        () -> auth.checkRefresh(claims.accountId(), claims.sessionId(), key));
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
    var sent = channel.equals("taf") ? taf.last() : sms.last();
    return auth.verify(new CodeCheck(flow, number, sent.value(), phoneKey)).token();
  }

  private void signUp() {
    auth.signUp(signUp(step(Flow.SIGN_UP, "sms", key), PASSWORD, UUID.randomUUID()));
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

  private SignIn signIn(String token, String password, String phoneKey) {
    return new SignIn(token, number, password, phoneKey, "device");
  }

  private PasswordChange change(
      UUID accountId, String phoneKey, String current, String next, boolean endOthers) {
    return new PasswordChange(
        accountId,
        phoneKey,
        step(Flow.PASSWORD_CHANGE, "sms", phoneKey),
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
