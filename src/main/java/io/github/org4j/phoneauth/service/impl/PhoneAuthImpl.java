package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.error.enums.ErrorExceptionStatus;
import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.idempotency.Idempotency;
import io.github.org4j.otp.IssuedCode;
import io.github.org4j.otp.IssuedStep;
import io.github.org4j.otp.OtpRequest;
import io.github.org4j.otp.OtpService;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.crypto.KeyedHash;
import io.github.org4j.phoneauth.entity.Account;
import io.github.org4j.phoneauth.entity.Consent;
import io.github.org4j.phoneauth.entity.Phone;
import io.github.org4j.phoneauth.entity.Session;
import io.github.org4j.phoneauth.enums.Closure;
import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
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
import io.github.org4j.phoneauth.repository.AccountRepository;
import io.github.org4j.phoneauth.repository.ConsentRepository;
import io.github.org4j.phoneauth.repository.PhoneRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.service.Assurance;
import io.github.org4j.phoneauth.service.AuthAccountService;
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
  private final AccountRepository accounts;
  private final PhoneRepository phones;
  private final SessionRepository sessions;
  private final ConsentRepository consents;
  private final TransactionTemplate transaction;
  private final AuthAccountService authAccounts;
  private final KeyedHash hash;
  private final Passwords passwords;
  private final PasswordLockout lockout;
  private final Tickets tickets;
  private final Idempotency idempotency;
  private final Duration requestIdLifetime;
  private final ApplicationEventPublisher events;
  private final Set<String> testNumbers;
  private final @Nullable String testCode;

  private record Caller(Session session, Account account) {}

  public PhoneAuthImpl(
      OtpService otp,
      Duration codeLifetime,
      List<CodeChannel> channels,
      Assurance assurance,
      AccountRepository accounts,
      PhoneRepository phones,
      SessionRepository sessions,
      ConsentRepository consents,
      TransactionTemplate transaction,
      AuthAccountService authAccounts,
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
    this.accounts = accounts;
    this.phones = phones;
    this.sessions = sessions;
    this.consents = consents;
    this.transaction = transaction;
    this.authAccounts = authAccounts;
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
        otp.verifyForStep(otpRequest(check.flow(), numberHash, check.key(), null), check.code());
    return new Step(
        step.token(),
        step.expiresAt(),
        accounts.existsByPhoneNumberHashAndClosedAtIsNull(numberHash));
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
    Account account = accounts.findByPhoneNumberHashAndClosedAtIsNull(numberHash).orElse(null);
    if (account == null) {
      passwords.spendTimeOf(signIn.password());
      throw wrongPassword(numberHash, null, signIn.phoneNumber(), signIn.language());
    }
    requirePassword(account, signIn.phoneNumber(), signIn.language(), signIn.password());
    if (passwords.outdated(account.getPasswordHash())) {
      accounts.updatePasswordHashById(
          account.getId(), passwords.hash(passwords.accepted(signIn.password())));
    }
    Session session =
        startSession(
            account,
            signIn.key(),
            signIn.deviceId(),
            level(proof, account.getId(), signIn.phoneNumber(), signIn.language()));
    events.publishEvent(signedIn(account, session, signIn.phoneNumber()));
    return tickets.issue(session);
  }

  @Override
  public void signOut(UUID accountId, String key) {
    sessions.updateEndedAtByAccountIdAndKeyThumbprint(accountId, key, Instant.now());
    events.publishEvent(new SignedOut(accountId, key));
  }

  @Override
  public void changePassword(PasswordChange change) {
    Caller caller = caller(change.accountId(), change.key());
    Account account = caller.account();
    idempotency.run(
        change.key(),
        change.requestId().toString(),
        requestHash(
            PhoneAuthConstants.CHANGE_PASSWORD,
            Flow.PASSWORD_CHANGE,
            account.getPhoneNumberHash(),
            ""),
        () -> {
          requireLevel(caller);
          lockout.refuseWhileLocked(account.getPhoneNumberHash());
          String newPassword = passwords.accepted(change.newPassword());
          requireConfirmed(
              spend(
                  Flow.PASSWORD_CHANGE,
                  account.getPhoneNumberHash(),
                  change.key(),
                  change.stepToken()),
              account);
          requirePassword(account, null, null, change.currentPassword());
          String passwordHash = passwords.hash(newPassword);
          transaction.executeWithoutResult(
              status -> {
                accounts.updatePasswordHashById(account.getId(), passwordHash);
                if (change.endOtherSessions()) {
                  sessions.updateEndedAtByAccountIdExceptKeyThumbprint(
                      account.getId(), change.key(), Instant.now());
                }
              });
          events.publishEvent(new PasswordChanged(account.getId(), false));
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
    Account account =
        accounts
            .findByPhoneNumberHashAndClosedAtIsNull(numberHash)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.CREDENTIALS_INVALID));
    if (!assurance.recovers(proof, account.getHighestLevel())) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
    int level = level(proof, account.getId(), recovery.phoneNumber(), recovery.language());
    accounts.updatePasswordHashById(account.getId(), passwords.hash(newPassword));
    lockout.succeeded(numberHash);
    Session session = startSession(account, recovery.key(), recovery.deviceId(), level);
    events.publishEvent(new PasswordChanged(account.getId(), true));
    events.publishEvent(signedIn(account, session, recovery.phoneNumber()));
    return tickets.issue(session);
  }

  @Override
  public void changeLanguage(UUID accountId, String key, Locale language) {
    caller(accountId, key);
    accounts.updateLanguageById(accountId, language.toLanguageTag());
  }

  @Override
  public void deleteAccount(Deletion deletion) {
    Caller caller = caller(deletion.accountId(), deletion.key());
    Account account = caller.account();
    idempotency.run(
        deletion.key(),
        deletion.requestId().toString(),
        requestHash(
            PhoneAuthConstants.DELETE_ACCOUNT, Flow.DELETION, account.getPhoneNumberHash(), ""),
        () -> {
          requireLevel(caller);
          lockout.refuseWhileLocked(account.getPhoneNumberHash());
          requireConfirmed(
              spend(
                  Flow.DELETION,
                  account.getPhoneNumberHash(),
                  deletion.key(),
                  deletion.stepToken()),
              account);
          requirePassword(account, null, null, deletion.password());
          authAccounts.close(account.getId(), Closure.DELETED);
        });
  }

  @Override
  public List<UUID> accountIds(String phoneNumber) {
    return accounts.findIdsByPhoneNumberHash(hash.of(phoneNumber));
  }

  @Override
  public void withdrawConsent(UUID accountId, String key) {
    requireLevel(caller(accountId, key));
    authAccounts.close(accountId, Closure.CONSENT_WITHDRAWN);
  }

  @Override
  public Claims takeTicket(String ticket, String key) {
    return claims(openSession(tickets.take(ticket, key), key));
  }

  @Override
  public Claims checkRefresh(UUID accountId, UUID sessionId, String key) {
    Session session = openSession(sessionId, key);
    if (!session.getAccountId().equals(accountId)) {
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
    if (accounts.existsByPhoneNumberHashAndClosedAtIsNull(numberHash)) {
      throw new GeneralException(PhoneAuthExceptionStatus.ACCOUNT_EXISTS);
    }
    Proof proof = spend(Flow.SIGN_UP, numberHash, signUp.key(), signUp.stepToken());
    UUID accountId = UUID.randomUUID();
    if (!proof.channel().equals(PhoneAuthConstants.TEST_CHANNEL)) {
      assurance.admit(proof, accountId, signUp.phoneNumber());
    }
    Account account =
        new Account(
            accountId,
            numberHash,
            passwords.hash(password),
            signUp.language().toLanguageTag(),
            PhoneAuthConstants.FIRST_LEVEL);
    try {
      transaction.executeWithoutResult(
          status -> {
            accounts.saveAndFlush(account);
            phones.saveAndFlush(
                new Phone(UUID.randomUUID(), account.getId(), signUp.key(), signUp.deviceId()));
            consents.saveAndFlush(
                new Consent(
                    UUID.randomUUID(),
                    account.getId(),
                    signUp.consentKind(),
                    signUp.consentVersion(),
                    signUp.deviceId(),
                    signUp.address()));
          });
    } catch (DataIntegrityViolationException e) {
      throw new GeneralException(PhoneAuthExceptionStatus.ACCOUNT_EXISTS);
    }
    events.publishEvent(
        new AccountOpened(account.getId(), signUp.phoneNumber(), signUp.language()));
  }

  private void requirePassword(
      Account account, @Nullable String phoneNumber, @Nullable Locale language, String password) {
    if (!passwords.matches(password, account.getPasswordHash())) {
      throw wrongPassword(account.getPhoneNumberHash(), account.getId(), phoneNumber, language);
    }
    lockout.succeeded(account.getPhoneNumberHash());
  }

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
    Session session =
        sessions
            .findOpenByAccountIdAndKeyThumbprint(accountId, key)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
    Account account =
        accounts
            .findByIdAndClosedAtIsNull(accountId)
            .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
    return new Caller(session, account);
  }

  private int level(Proof proof, UUID accountId, String phoneNumber, Locale language) {
    return proof.channel().equals(PhoneAuthConstants.TEST_CHANNEL)
        ? PhoneAuthConstants.FIRST_LEVEL
        : assurance.level(proof, accountId, phoneNumber, language);
  }

  private void requireConfirmed(Proof proof, Account account) {
    if (!assurance.confirms(proof, account.getHighestLevel())) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
  }

  private static void requireLevel(Caller caller) {
    if (caller.session().getLevel() < caller.account().getHighestLevel()) {
      throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
    }
  }

  private Proof spend(Flow flow, String numberHash, String key, String token) {
    String note =
        Objects.requireNonNull(
            otp.spendStep(otpRequest(flow, numberHash, key, null), token).note());
    int at = note.lastIndexOf(PhoneAuthConstants.NOTE_SEPARATOR);
    return new Proof(note.substring(0, at), UUID.fromString(note.substring(at + 1)));
  }

  private Session openSession(UUID sessionId, String key) {
    return sessions
        .findOpenById(sessionId)
        .filter(session -> session.getKeyThumbprint().equals(key))
        .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
  }

  private Session startSession(Account account, String key, String deviceId, int level) {
    return Objects.requireNonNull(
        transaction.execute(
            status -> {
              UUID phone =
                  phones
                      .findIdByAccountIdAndKeyThumbprint(account.getId(), key)
                      .orElseGet(
                          () ->
                              phones
                                  .saveAndFlush(
                                      new Phone(UUID.randomUUID(), account.getId(), key, deviceId))
                                  .getId());
              sessions.updateEndedAtByKeyThumbprint(key, Instant.now());
              Session session =
                  sessions.saveAndFlush(
                      new Session(UUID.randomUUID(), account.getId(), phone, key, level));
              accounts.updateHighestLevelById(account.getId(), level);
              return session;
            }));
  }

  private String requestHash(String operation, Flow flow, String numberHash, String detail) {
    return hash.of(
        String.join(PhoneAuthConstants.SEPARATOR, operation, flow.name(), numberHash, detail));
  }

  private static SignedIn signedIn(Account account, Session session, String phoneNumber) {
    return new SignedIn(
        account.getId(),
        session.getId(),
        phoneNumber,
        Locale.forLanguageTag(account.getLanguage()),
        session.getLevel());
  }

  private static Claims claims(Session session) {
    return new Claims(
        session.getAccountId(), session.getPhoneId(), session.getId(), session.getLevel());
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
