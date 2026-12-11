package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.error.enums.ErrorExceptionStatus;
import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.idempotency.Idempotency;
import io.github.org4j.otp.IssuedCode;
import io.github.org4j.otp.IssuedStep;
import io.github.org4j.otp.OtpExceptionStatus;
import io.github.org4j.otp.OtpRequest;
import io.github.org4j.otp.OtpService;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.enums.Closure;
import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.event.AccountClosed;
import io.github.org4j.phoneauth.event.AccountOpened;
import io.github.org4j.phoneauth.event.PasswordChanged;
import io.github.org4j.phoneauth.event.SignInLocked;
import io.github.org4j.phoneauth.event.SignedIn;
import io.github.org4j.phoneauth.event.SignedOut;
import io.github.org4j.phoneauth.model.Claims;
import io.github.org4j.phoneauth.model.Code;
import io.github.org4j.phoneauth.model.CodeCheck;
import io.github.org4j.phoneauth.model.CodeRequest;
import io.github.org4j.phoneauth.model.Deletion;
import io.github.org4j.phoneauth.model.PasswordChange;
import io.github.org4j.phoneauth.model.Proof;
import io.github.org4j.phoneauth.model.Recovery;
import io.github.org4j.phoneauth.model.SignIn;
import io.github.org4j.phoneauth.model.SignUp;
import io.github.org4j.phoneauth.model.Step;
import io.github.org4j.phoneauth.model.Ticket;
import io.github.org4j.phoneauth.repository.Store;
import io.github.org4j.phoneauth.service.Assurance;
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
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;

@Slf4j
public final class DefaultPhoneAuth implements PhoneAuth {

  private final OtpService otp;
  private final Duration codeLifetime;
  private final Map<String, CodeChannel> channels = new HashMap<>();
  private final Assurance assurance;
  private final Store store;
  private final KeyedHash hash;
  private final Passwords passwords;
  private final PasswordLockout lockout;
  private final Tickets tickets;
  private final Idempotency idempotency;
  private final ApplicationEventPublisher events;
  private final Set<String> testNumbers;
  private final @Nullable String testCode;

  private record Caller(Store.Session session, Store.Account account) {}

  public DefaultPhoneAuth(
      OtpService otp,
      Duration codeLifetime,
      List<CodeChannel> channels,
      Assurance assurance,
      Store store,
      KeyedHash hash,
      Passwords passwords,
      PasswordLockout lockout,
      Tickets tickets,
      Idempotency idempotency,
      ApplicationEventPublisher events,
      Set<String> testNumbers,
      @Nullable String testCode) {
    this.otp = otp;
    this.codeLifetime = codeLifetime;
    channels.forEach(channel -> this.channels.put(channel.name(), channel));
    this.assurance = assurance;
    this.store = store;
    this.hash = hash;
    this.passwords = passwords;
    this.lockout = lockout;
    this.tickets = tickets;
    this.idempotency = idempotency;
    this.events = events;
    this.testNumbers = Set.copyOf(testNumbers);
    this.testCode = testCode;
  }

  // The phone's DPoP key is the client of a request id: these calls come before any token.
  @Override
  public Instant requestCode(CodeRequest request) {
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
                    PhoneAuthConstants.REQUEST_CODE, request.flow(), numberHash, request.channel()),
                Instant.class,
                () -> send(channel, request, numberHash))
            .response());
  }

  @Override
  public Step verify(CodeCheck check) {
    String numberHash = hash.of(check.phoneNumber());
    IssuedStep step =
        translated(
            () ->
                otp.verifyForStep(
                    otpRequest(check.flow(), numberHash, check.key(), null), check.code()));
    return new Step(step.token(), step.expiresAt(), store.hasAccount(numberHash));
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
    Proof proof = spend(Flow.SIGN_IN, numberHash, signIn.key(), signIn.stepToken());
    Store.Account account = store.account(numberHash).orElse(null);
    if (account == null) {
      passwords.spendTimeOf(signIn.password());
      throw wrongPassword(numberHash, null, signIn.phoneNumber(), signIn.language());
    }
    requirePassword(account, signIn.phoneNumber(), signIn.language(), signIn.password());
    if (passwords.outdated(account.passwordHash())) {
      store.setPassword(account.id(), passwords.hash(passwords.accepted(signIn.password())));
    }
    Store.Session session =
        store.signIn(
            account,
            signIn.key(),
            signIn.deviceId(),
            level(proof, account.id(), signIn.phoneNumber(), signIn.language()));
    events.publishEvent(signedIn(account, session, signIn.phoneNumber()));
    return tickets.issue(session);
  }

  @Override
  public void signOut(UUID accountId, String key) {
    store.endSession(accountId, key);
    events.publishEvent(new SignedOut(accountId, key));
  }

  // The level, the lockout and the new password are checked before the step token is spent; a
  // wrong current password is spent with it, and counts toward the lockout.
  @Override
  public void changePassword(PasswordChange change) {
    Caller caller = caller(change.accountId(), change.key());
    Store.Account account = caller.account();
    idempotency.run(
        change.key(),
        change.requestId().toString(),
        requestHash(
            PhoneAuthConstants.CHANGE_PASSWORD,
            Flow.PASSWORD_CHANGE,
            account.phoneNumberHash(),
            ""),
        () -> {
          requireLevel(caller);
          lockout.refuseWhileLocked(account.phoneNumberHash());
          String newPassword = passwords.accepted(change.newPassword());
          requireConfirmed(
              spend(
                  Flow.PASSWORD_CHANGE,
                  account.phoneNumberHash(),
                  change.key(),
                  change.stepToken()),
              account);
          requirePassword(account, null, null, change.currentPassword());
          store.changePassword(
              account.id(), passwords.hash(newPassword), change.key(), change.endOtherSessions());
          events.publishEvent(new PasswordChanged(account.id(), false));
        });
  }

  // The new password is checked before the step token is spent; whether the proof is enough
  // depends on the account's highest level, which only the step's proof can tell.
  @Override
  public Ticket recoverPassword(Recovery recovery) {
    String numberHash = hash.of(recovery.phoneNumber());
    String newPassword = passwords.accepted(recovery.newPassword());
    return recover(
        recovery,
        numberHash,
        newPassword,
        spend(Flow.RECOVERY, numberHash, recovery.key(), recovery.stepToken()));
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
  public Proof takeStep(Flow flow, String phoneNumber, String key, String stepToken) {
    return spend(flow, hash.of(phoneNumber), key, stepToken);
  }

  private Ticket recover(Recovery recovery, String numberHash, String newPassword, Proof proof) {
    Store.Account account =
        store
            .account(numberHash)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.CREDENTIALS_INVALID));
    if (!assurance.recovers(proof, account.highestLevel())) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
    int level = level(proof, account.id(), recovery.phoneNumber(), recovery.language());
    store.setPassword(account.id(), passwords.hash(newPassword));
    lockout.succeeded(numberHash);
    Store.Session session = store.signIn(account, recovery.key(), recovery.deviceId(), level);
    events.publishEvent(new PasswordChanged(account.id(), true));
    events.publishEvent(signedIn(account, session, recovery.phoneNumber()));
    return tickets.issue(session);
  }

  @Override
  public void changeLanguage(UUID accountId, String key, Locale language) {
    caller(accountId, key);
    store.setLanguage(accountId, language.toLanguageTag());
  }

  @Override
  public void deleteAccount(Deletion deletion) {
    Caller caller = caller(deletion.accountId(), deletion.key());
    Store.Account account = caller.account();
    idempotency.run(
        deletion.key(),
        deletion.requestId().toString(),
        requestHash(
            PhoneAuthConstants.DELETE_ACCOUNT, Flow.DELETION, account.phoneNumberHash(), ""),
        () -> {
          requireLevel(caller);
          lockout.refuseWhileLocked(account.phoneNumberHash());
          requireConfirmed(
              spend(Flow.DELETION, account.phoneNumberHash(), deletion.key(), deletion.stepToken()),
              account);
          requirePassword(account, null, null, deletion.password());
          store.close(account.id());
          events.publishEvent(new AccountClosed(account.id(), Closure.DELETED));
        });
  }

  @Override
  public List<UUID> accountIds(String phoneNumber) {
    return store.accountIds(hash.of(phoneNumber));
  }

  @Override
  public void withdrawConsent(UUID accountId, String key) {
    requireLevel(caller(accountId, key));
    store.close(accountId);
    events.publishEvent(new AccountClosed(accountId, Closure.CONSENT_WITHDRAWN));
  }

  @Override
  public Claims takeTicket(String ticket, String key) {
    return claims(openSession(tickets.take(ticket, key), key));
  }

  @Override
  public Claims checkRefresh(UUID accountId, UUID sessionId, String key) {
    Store.Session session = openSession(sessionId, key);
    if (!session.accountId().equals(accountId)) {
      throw new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID);
    }
    return claims(session);
  }

  private Instant send(CodeChannel channel, CodeRequest request, String numberHash) {
    OtpRequest otpRequest =
        otpRequest(request.flow(), numberHash, request.key(), request.device().address());
    UUID sendId = UUID.randomUUID();
    if (testCode != null && testNumbers.contains(request.phoneNumber())) {
      return translated(
              () ->
                  otp.issue(
                      otpRequest,
                      PhoneAuthConstants.TEST_CHANNEL + PhoneAuthConstants.NOTE_SEPARATOR + sendId,
                      testCode))
          .expiresAt();
    }
    IssuedCode issued =
        translated(
            () ->
                otp.issue(otpRequest, channel.name() + PhoneAuthConstants.NOTE_SEPARATOR + sendId));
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
      otp.withdraw(otpRequest);
      throw e;
    } catch (RuntimeException e) {
      log.warn(
          PhoneAuthConstants.LOG_NOT_SENT,
          channel.name(),
          request.flow(),
          e.getClass().getSimpleName());
      otp.withdraw(otpRequest);
      throw new GeneralException(PhoneAuthExceptionStatus.PROVIDER_UNAVAILABLE);
    }
    return issued.expiresAt();
  }

  // The number and the password are checked before the step token is spent, so a refused
  // sign-up can be corrected and sent again with the same token.
  private void open(SignUp signUp, String numberHash) {
    String password = passwords.accepted(signUp.password());
    if (store.hasAccount(numberHash)) {
      throw new GeneralException(PhoneAuthExceptionStatus.ACCOUNT_EXISTS);
    }
    Proof proof = spend(Flow.SIGN_UP, numberHash, signUp.key(), signUp.stepToken());
    UUID accountId = UUID.randomUUID();
    if (!proof.channel().equals(PhoneAuthConstants.TEST_CHANNEL)) {
      assurance.admit(proof, accountId, signUp.phoneNumber());
    }
    Store.Account account =
        new Store.Account(
            accountId,
            numberHash,
            passwords.hash(password),
            signUp.language().toLanguageTag(),
            PhoneAuthConstants.FIRST_LEVEL);
    try {
      store.open(
          account,
          signUp.key(),
          signUp.deviceId(),
          signUp.consentKind(),
          signUp.consentVersion(),
          signUp.address());
    } catch (DataIntegrityViolationException e) {
      throw new GeneralException(PhoneAuthExceptionStatus.ACCOUNT_EXISTS);
    }
    events.publishEvent(new AccountOpened(account.id(), signUp.phoneNumber(), signUp.language()));
  }

  private void requirePassword(
      Store.Account account,
      @Nullable String phoneNumber,
      @Nullable Locale language,
      String password) {
    if (!passwords.matches(password, account.passwordHash())) {
      throw wrongPassword(account.phoneNumberHash(), account.id(), phoneNumber, language);
    }
    lockout.succeeded(account.phoneNumberHash());
  }

  // Counts the wrong password; the answer is the same whether or not the number has an account.
  private GeneralException wrongPassword(
      String numberHash,
      @Nullable UUID accountId,
      @Nullable String phoneNumber,
      @Nullable Locale language) {
    if (lockout.failed(numberHash)) {
      events.publishEvent(new SignInLocked(accountId, phoneNumber, language, lockout.lockout()));
    }
    return new GeneralException(PhoneAuthExceptionStatus.CREDENTIALS_INVALID);
  }

  private Caller caller(UUID accountId, String key) {
    Store.Session session =
        store
            .openSession(accountId, key)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
    Store.Account account =
        store
            .account(accountId)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
    return new Caller(session, account);
  }

  private int level(Proof proof, UUID accountId, String phoneNumber, Locale language) {
    return proof.channel().equals(PhoneAuthConstants.TEST_CHANNEL)
        ? PhoneAuthConstants.FIRST_LEVEL
        : assurance.level(proof, accountId, phoneNumber, language);
  }

  private void requireConfirmed(Proof proof, Store.Account account) {
    if (!assurance.confirms(proof, account.highestLevel())) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
  }

  private static void requireLevel(Caller caller) {
    if (caller.session().level() < caller.account().highestLevel()) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
  }

  private Proof spend(Flow flow, String numberHash, String key, String token) {
    String note =
        Objects.requireNonNull(
            translated(() -> otp.spendStep(otpRequest(flow, numberHash, key, null), token)).note());
    int at = note.lastIndexOf(PhoneAuthConstants.NOTE_SEPARATOR);
    return new Proof(note.substring(0, at), UUID.fromString(note.substring(at + 1)));
  }

  private Store.Session openSession(UUID sessionId, String key) {
    return store
        .openSession(sessionId)
        .filter(session -> session.key().equals(key))
        .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
  }

  private String requestHash(String operation, Flow flow, String numberHash, String detail) {
    return hash.of(
        String.join(PhoneAuthConstants.SEPARATOR, operation, flow.name(), numberHash, detail));
  }

  private static SignedIn signedIn(
      Store.Account account, Store.Session session, String phoneNumber) {
    return new SignedIn(
        account.id(),
        session.id(),
        phoneNumber,
        Locale.forLanguageTag(account.language()),
        session.level());
  }

  private static Claims claims(Store.Session session) {
    return new Claims(session.accountId(), session.phoneId(), session.id(), session.level());
  }

  private static OtpRequest otpRequest(
      Flow flow, String numberHash, String key, @Nullable String address) {
    return new OtpRequest(flow.name(), numberHash, key, address);
  }

  private static <T> T translated(Supplier<T> call) {
    try {
      return call.get();
    } catch (GeneralException e) {
      if (!(e.getStatus() instanceof OtpExceptionStatus status)) {
        throw e;
      }
      PhoneAuthExceptionStatus translated =
          switch (status) {
            case OTP_EXPIRED, OTP_INVALID -> PhoneAuthExceptionStatus.CODE_INVALID;
            case OTP_ATTEMPTS_EXCEEDED -> PhoneAuthExceptionStatus.CODE_LOCKED;
            case OTP_SEND_LIMIT, OTP_RESEND_TOO_EARLY -> PhoneAuthExceptionStatus.CODE_TOO_SOON;
            case OTP_UNAVAILABLE -> PhoneAuthExceptionStatus.PROVIDER_UNAVAILABLE;
            case OTP_STEP_INVALID -> PhoneAuthExceptionStatus.STEP_INVALID;
          };
      GeneralException answer = new GeneralException(translated);
      Duration wait = e.getRetryAfter();
      throw wait == null ? answer : answer.retryAfter(wait);
    }
  }
}
