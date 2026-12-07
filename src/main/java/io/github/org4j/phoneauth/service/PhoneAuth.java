package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.enums.Flow;
import io.github.org4j.phoneauth.model.Claims;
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
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Sign-up, sign-in and sign-out by phone. Every refusal is a {@code GeneralException} with a {@link
 * PhoneAuthExceptionStatus}; every change, once committed, is published as an event such as {@link
 * SignedIn}.
 */
public interface PhoneAuth {

  /** Sends a code; when it expires. */
  Instant requestCode(CodeRequest request);

  Step verify(CodeCheck check);

  /** The number and the password are checked before the step token is spent. */
  void signUp(SignUp signUp);

  /**
   * The step token is spent before the password is checked. A session opens on this phone at the
   * level its code proves, ending any session open on it before.
   */
  Ticket signIn(SignIn signIn);

  /** Ends the account's session on this phone; its refresh is refused from then on. */
  void signOut(UUID accountId, String key);

  /** Allowed to a session at least as high as the account's highest level. */
  void changePassword(PasswordChange change);

  /**
   * A new password for an account whose highest level the proof is enough for; a session opens on
   * this phone, and the account's other sessions stay.
   */
  Ticket recoverPassword(Recovery recovery);

  /**
   * As {@link #recoverPassword(Recovery)}, with a proof in place of the recovery's step token: one
   * that {@link #takeStep} gave and the app checked further. The recovery's step token is not read.
   */
  Ticket recoverPassword(Recovery recovery, Proof proof);

  /**
   * Spends a step token of this flow, number and key, and gives what its code proved: for an app
   * that checks more before the step goes on.
   */
  Proof takeStep(Flow flow, String phoneNumber, String key, String stepToken);

  void changeLanguage(UUID accountId, String key, Locale language);

  /** Every account opened with this number, open or closed, newest first, by its keyed hash. */
  List<UUID> accountIds(String phoneNumber);

  /**
   * Closes the account, with a code and the password, from a session at least as high as its
   * highest level. Its sessions end and its number is free for a new sign-up.
   */
  void deleteAccount(Deletion deletion);

  /** Closes the account as {@link #deleteAccount} does, without a code. */
  void withdrawConsent(UUID accountId, String key);

  /** For the token server: spends a ticket shown with the key it was issued for. */
  Claims takeTicket(String ticket, String key);

  /** For the token server: whether the session may refresh, and its claims now. */
  Claims checkRefresh(UUID accountId, UUID sessionId, String key);
}
