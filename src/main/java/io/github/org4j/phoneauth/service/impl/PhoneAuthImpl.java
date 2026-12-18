package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.error.enums.ErrorExceptionStatus;
import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.idempotency.Idempotency;
import io.github.org4j.otp.IssuedCode;
import io.github.org4j.otp.IssuedFlowToken;
import io.github.org4j.otp.OtpRequest;
import io.github.org4j.otp.OtpService;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.crypto.KeyedHash;
import io.github.org4j.phoneauth.entity.Consent;
import io.github.org4j.phoneauth.entity.Device;
import io.github.org4j.phoneauth.entity.Session;
import io.github.org4j.phoneauth.entity.User;
import io.github.org4j.phoneauth.enums.ClosureReason;
import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.event.PasswordChanged;
import io.github.org4j.phoneauth.event.SignInLocked;
import io.github.org4j.phoneauth.event.SignedIn;
import io.github.org4j.phoneauth.event.SignedOut;
import io.github.org4j.phoneauth.event.SignedUp;
import io.github.org4j.phoneauth.model.Claims;
import io.github.org4j.phoneauth.model.Closure;
import io.github.org4j.phoneauth.model.Code;
import io.github.org4j.phoneauth.model.CodeCheck;
import io.github.org4j.phoneauth.model.CodeRequest;
import io.github.org4j.phoneauth.model.FlowToken;
import io.github.org4j.phoneauth.model.PasswordChange;
import io.github.org4j.phoneauth.model.Proof;
import io.github.org4j.phoneauth.model.Recovery;
import io.github.org4j.phoneauth.model.SignIn;
import io.github.org4j.phoneauth.model.SignUp;
import io.github.org4j.phoneauth.model.Ticket;
import io.github.org4j.phoneauth.repository.ConsentRepository;
import io.github.org4j.phoneauth.repository.DeviceRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.repository.UserRepository;
import io.github.org4j.phoneauth.service.Assurance;
import io.github.org4j.phoneauth.service.AuthUserService;
import io.github.org4j.phoneauth.service.CodeChannel;
import io.github.org4j.phoneauth.service.PhoneAuth;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;

public final class PhoneAuthImpl implements PhoneAuth {

  private final OtpService otp;
  private final Duration codeLifetime;
  private final Map<String, CodeChannel> channels = new HashMap<>();
  private final Assurance assurance;
  private final UserRepository users;
  private final DeviceRepository devices;
  private final SessionRepository sessions;
  private final ConsentRepository consents;
  private final TransactionTemplate transaction;
  private final AuthUserService authUsers;
  private final KeyedHash hash;
  private final Passwords passwords;
  private final PasswordLockout lockout;
  private final Tickets tickets;
  private final Idempotency idempotency;
  private final Duration requestIdLifetime;
  private final ApplicationEventPublisher events;
  private final Set<String> testNumbers;
  private final @Nullable String testCode;

  private record Caller(Session session, User user) {}

  public PhoneAuthImpl(
      OtpService otp,
      Duration codeLifetime,
      List<CodeChannel> channels,
      Assurance assurance,
      UserRepository users,
      DeviceRepository devices,
      SessionRepository sessions,
      ConsentRepository consents,
      TransactionTemplate transaction,
      AuthUserService authUsers,
      KeyedHash hash,
      Passwords passwords,
      PasswordLockout lockout,
      Tickets tickets,
      Idempotency idempotency,
      Duration requestIdLifetime,
      ApplicationEventPublisher events,
      Set<String> testNumbers,
      @Nullable String testCode) {
    this.otp = otp;
    this.codeLifetime = codeLifetime;
    channels.forEach(channel -> this.channels.put(channel.name(), channel));
    this.assurance = assurance;
    this.users = users;
    this.devices = devices;
    this.sessions = sessions;
    this.consents = consents;
    this.transaction = transaction;
    this.authUsers = authUsers;
    this.hash = hash;
    this.passwords = passwords;
    this.lockout = lockout;
    this.tickets = tickets;
    this.idempotency = idempotency;
    this.requestIdLifetime = requestIdLifetime;
    this.events = events;
    this.testNumbers = Set.copyOf(testNumbers);
    this.testCode = testCode;
  }

  // The device's DPoP key is the client of a request id: these calls come before any token.
  @Override
  public Instant sendCode(CodeRequest request) {
    CodeChannel channel = channels.get(request.channel());
    if (channel == null) {
      throw new GeneralException(ErrorExceptionStatus.INTERNAL_ERROR);
    }
    String numberHash = hash.of(request.phoneNumber());
    return Objects.requireNonNull(
        idempotency
            .execute(
                request.key(),
                request.requestId().toString(),
                requestHash(
                    PhoneAuthConstants.SEND_CODE, request.flow(), numberHash, request.channel()),
                Instant.class,
                () -> send(channel, request, numberHash))
            .response());
  }

  @Override
  public FlowToken verifyCode(CodeCheck check) {
    String numberHash = hash.of(check.phoneNumber());
    IssuedFlowToken flowToken =
        otp.verifyForFlowToken(
            otpRequest(check.flow(), numberHash, check.key(), null), check.code());
    return new FlowToken(
        flowToken.token(),
        flowToken.expiresAt(),
        users.existsByPhoneNumberHashAndClosedAtIsNull(numberHash));
  }

  @Override
  public void signUp(SignUp signUp) {
    String numberHash = hash.of(signUp.phoneNumber());
    idempotency.run(
        signUp.key(),
        signUp.requestId().toString(),
        requestHash(PhoneAuthConstants.SIGN_UP, Flow.SIGN_UP, numberHash, ""),
        () -> open(signUp, numberHash));
  }

  @Override
  public Ticket signIn(SignIn signIn) {
    String numberHash = hash.of(signIn.phoneNumber());
    lockout.refuseWhileLocked(numberHash);
    Proof proof = spend(Flow.SIGN_IN, numberHash, signIn.key(), signIn.flowToken());
    User user = users.findByPhoneNumberHashAndClosedAtIsNull(numberHash).orElse(null);
    if (user == null) {
      passwords.spendTimeOf(signIn.password());
      throw wrongPassword(numberHash, null, signIn.phoneNumber(), signIn.language());
    }
    requirePassword(user, signIn.phoneNumber(), signIn.language(), signIn.password());
    if (passwords.outdated(user.getPasswordHash())) {
      users.updatePasswordHashById(
          user.getId(), passwords.hash(passwords.accepted(signIn.password())));
    }
    Session session =
        startSession(
            user,
            signIn.key(),
            level(proof, user.getId(), signIn.phoneNumber(), signIn.language()));
    events.publishEvent(signedIn(user, session, signIn.phoneNumber()));
    return tickets.issue(session);
  }

  @Override
  public void signOut(UUID userId, String key) {
    sessions.updateEndedAtByUserIdAndKeyThumbprint(userId, key, Instant.now());
    events.publishEvent(new SignedOut(userId, key));
  }

  @Override
  public void updatePassword(PasswordChange change) {
    Caller caller = caller(change.userId(), change.key());
    User user = caller.user();
    idempotency.run(
        change.key(),
        change.requestId().toString(),
        requestHash(
            PhoneAuthConstants.UPDATE_PASSWORD,
            Flow.PASSWORD_CHANGE,
            user.getPhoneNumberHash(),
            ""),
        () -> {
          requireLevel(caller);
          lockout.refuseWhileLocked(user.getPhoneNumberHash());
          String newPassword = passwords.accepted(change.newPassword());
          requireConfirmed(
              spend(
                  Flow.PASSWORD_CHANGE,
                  user.getPhoneNumberHash(),
                  change.key(),
                  change.flowToken()),
              user);
          requirePassword(user, null, null, change.currentPassword());
          String passwordHash = passwords.hash(newPassword);
          transaction.executeWithoutResult(
              status -> {
                users.updatePasswordHashById(user.getId(), passwordHash);
                if (change.endOtherSessions()) {
                  sessions.updateEndedAtByUserIdExceptKeyThumbprint(
                      user.getId(), change.key(), Instant.now());
                }
              });
          events.publishEvent(new PasswordChanged(user.getId(), false));
        });
  }

  @Override
  public Ticket recoverPassword(Recovery recovery) {
    String numberHash = hash.of(recovery.phoneNumber());
    String newPassword = passwords.accepted(recovery.newPassword());
    return recover(
        recovery,
        numberHash,
        newPassword,
        spend(Flow.RECOVERY, numberHash, recovery.key(), recovery.flowToken()));
  }

  @Override
  public Ticket recoverPassword(Recovery recovery, Proof proof) {
    return recover(
        recovery,
        hash.of(recovery.phoneNumber()),
        passwords.accepted(recovery.newPassword()),
        proof);
  }

  @Override
  public Proof spendFlowToken(Flow flow, String phoneNumber, String key, String flowToken) {
    return spend(flow, hash.of(phoneNumber), key, flowToken);
  }

  private Ticket recover(Recovery recovery, String numberHash, String newPassword, Proof proof) {
    User user =
        users
            .findByPhoneNumberHashAndClosedAtIsNull(numberHash)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.CREDENTIALS_INVALID));
    if (!assurance.recovers(proof, user.getHighestLevel())) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
    int level = level(proof, user.getId(), recovery.phoneNumber(), recovery.language());
    users.updatePasswordHashById(user.getId(), passwords.hash(newPassword));
    lockout.succeeded(numberHash);
    Session session = startSession(user, recovery.key(), level);
    events.publishEvent(new PasswordChanged(user.getId(), true));
    events.publishEvent(signedIn(user, session, recovery.phoneNumber()));
    return tickets.issue(session);
  }

  @Override
  public void updateLanguage(UUID userId, String key, Locale language) {
    caller(userId, key);
    users.updateLanguageById(userId, language.toLanguageTag());
  }

  @Override
  public void close(Closure closure) {
    Caller caller = caller(closure.userId(), closure.key());
    User user = caller.user();
    idempotency.run(
        closure.key(),
        closure.requestId().toString(),
        requestHash(PhoneAuthConstants.CLOSE_USER, Flow.CLOSURE, user.getPhoneNumberHash(), ""),
        () -> {
          requireLevel(caller);
          lockout.refuseWhileLocked(user.getPhoneNumberHash());
          requireConfirmed(
              spend(Flow.CLOSURE, user.getPhoneNumberHash(), closure.key(), closure.flowToken()),
              user);
          requirePassword(user, null, null, closure.password());
          authUsers.close(user.getId(), ClosureReason.CONSENT_WITHDRAWN);
        });
  }

  @Override
  public List<UUID> findUserIds(String phoneNumber) {
    return users.findIdsByPhoneNumberHash(hash.of(phoneNumber));
  }

  @Override
  public Claims redeemTicket(String ticket, String key) {
    return claims(openSession(tickets.take(ticket, key), key));
  }

  @Override
  public Claims verifyRefresh(UUID userId, UUID sessionId, String key) {
    Session session = openSession(sessionId, key);
    if (!session.getUserId().equals(userId)) {
      throw new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID);
    }
    return claims(session);
  }

  private Instant send(CodeChannel channel, CodeRequest request, String numberHash) {
    OtpRequest otpRequest =
        otpRequest(request.flow(), numberHash, request.key(), request.device().address());
    UUID sendId = UUID.randomUUID();
    if (testCode != null && testNumbers.contains(request.phoneNumber())) {
      return otp.issue(
              otpRequest,
              PhoneAuthConstants.TEST_CHANNEL + PhoneAuthConstants.NOTE_SEPARATOR + sendId,
              testCode)
          .expiresAt();
    }
    IssuedCode issued =
        otp.issue(otpRequest, channel.name() + PhoneAuthConstants.NOTE_SEPARATOR + sendId);
    try {
      channel.send(
          new Code(
              request.flow(),
              request.phoneNumber(),
              issued.code(),
              codeLifetime,
              request.language(),
              request.device(),
              sendId));
    } catch (GeneralException e) {
      withdraw(otpRequest, e);
      throw e;
    } catch (RuntimeException e) {
      GeneralException unavailable =
          new GeneralException(PhoneAuthExceptionStatus.PROVIDER_UNAVAILABLE, e);
      withdraw(otpRequest, unavailable);
      throw unavailable;
    }
    return issued.expiresAt();
  }

  // A failed withdrawal must not hide why the code was not sent.
  private void withdraw(OtpRequest request, RuntimeException failure) {
    try {
      otp.withdraw(request);
    } catch (RuntimeException e) {
      failure.addSuppressed(e);
    }
  }

  private void open(SignUp signUp, String numberHash) {
    String password = passwords.accepted(signUp.password());
    if (users.existsByPhoneNumberHashAndClosedAtIsNull(numberHash)) {
      throw new GeneralException(PhoneAuthExceptionStatus.USER_EXISTS);
    }
    Proof proof = spend(Flow.SIGN_UP, numberHash, signUp.key(), signUp.flowToken());
    UUID userId = UUID.randomUUID();
    if (!proof.channel().equals(PhoneAuthConstants.TEST_CHANNEL)) {
      assurance.admit(proof, userId, signUp.phoneNumber());
    }
    User user =
        new User(
            userId,
            numberHash,
            passwords.hash(password),
            signUp.language().toLanguageTag(),
            PhoneAuthConstants.FIRST_LEVEL);
    try {
      transaction.executeWithoutResult(
          status -> {
            users.saveAndFlush(user);
            devices.saveAndFlush(new Device(UUID.randomUUID(), user.getId(), signUp.key()));
            consents.saveAndFlush(
                new Consent(
                    UUID.randomUUID(),
                    user.getId(),
                    signUp.consentKind(),
                    signUp.consentVersion(),
                    signUp.key(),
                    signUp.address()));
          });
    } catch (DataIntegrityViolationException e) {
      throw new GeneralException(PhoneAuthExceptionStatus.USER_EXISTS);
    }
    events.publishEvent(new SignedUp(user.getId(), signUp.phoneNumber(), signUp.language()));
  }

  private void requirePassword(
      User user, @Nullable String phoneNumber, @Nullable Locale language, String password) {
    if (!passwords.matches(password, user.getPasswordHash())) {
      throw wrongPassword(user.getPhoneNumberHash(), user.getId(), phoneNumber, language);
    }
    lockout.succeeded(user.getPhoneNumberHash());
  }

  private GeneralException wrongPassword(
      String numberHash,
      @Nullable UUID userId,
      @Nullable String phoneNumber,
      @Nullable Locale language) {
    if (lockout.failed(numberHash)) {
      events.publishEvent(new SignInLocked(userId, phoneNumber, language, lockout.lockout()));
    }
    return new GeneralException(PhoneAuthExceptionStatus.CREDENTIALS_INVALID);
  }

  private Caller caller(UUID userId, String key) {
    Session session =
        sessions
            .findOpenByUserIdAndKeyThumbprint(userId, key)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
    User user =
        users
            .findByIdAndClosedAtIsNull(userId)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
    return new Caller(session, user);
  }

  private int level(Proof proof, UUID userId, String phoneNumber, Locale language) {
    return proof.channel().equals(PhoneAuthConstants.TEST_CHANNEL)
        ? PhoneAuthConstants.FIRST_LEVEL
        : assurance.level(proof, userId, phoneNumber, language);
  }

  private void requireConfirmed(Proof proof, User user) {
    if (!assurance.confirms(proof, user.getHighestLevel())) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
  }

  private static void requireLevel(Caller caller) {
    if (caller.session().getLevel() < caller.user().getHighestLevel()) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
  }

  private Proof spend(Flow flow, String numberHash, String key, String token) {
    String note =
        Objects.requireNonNull(
            otp.spendFlowToken(otpRequest(flow, numberHash, key, null), token).note());
    int at = note.lastIndexOf(PhoneAuthConstants.NOTE_SEPARATOR);
    return new Proof(note.substring(0, at), UUID.fromString(note.substring(at + 1)));
  }

  private Session openSession(UUID sessionId, String key) {
    return sessions
        .findOpenById(sessionId)
        .filter(session -> session.getKeyThumbprint().equals(key))
        .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
  }

  private Session startSession(User user, String key, int level) {
    return Objects.requireNonNull(
        transaction.execute(
            status -> {
              UUID device =
                  devices
                      .findIdByUserIdAndKeyThumbprint(user.getId(), key)
                      .orElseGet(
                          () ->
                              devices
                                  .saveAndFlush(new Device(UUID.randomUUID(), user.getId(), key))
                                  .getId());
              sessions.updateEndedAtByKeyThumbprint(key, Instant.now());
              Session session =
                  sessions.saveAndFlush(
                      new Session(UUID.randomUUID(), user.getId(), device, key, level));
              users.updateHighestLevelById(user.getId(), level);
              return session;
            }));
  }

  private String requestHash(String operation, Flow flow, String numberHash, String detail) {
    return hash.of(
        String.join(PhoneAuthConstants.SEPARATOR, operation, flow.name(), numberHash, detail));
  }

  private static SignedIn signedIn(User user, Session session, String phoneNumber) {
    return new SignedIn(
        user.getId(),
        session.getId(),
        phoneNumber,
        Locale.forLanguageTag(user.getLanguage()),
        session.getLevel());
  }

  private static Claims claims(Session session) {
    return new Claims(
        session.getUserId(), session.getDeviceId(), session.getId(), session.getLevel());
  }

  private static OtpRequest otpRequest(
      Flow flow, String numberHash, String key, @Nullable String address) {
    return new OtpRequest(flow.name(), numberHash, key, address);
  }

  @Override
  public void purgeRequestIds() {
    idempotency.purgeBefore(Instant.now().minus(requestIdLifetime));
  }
}
