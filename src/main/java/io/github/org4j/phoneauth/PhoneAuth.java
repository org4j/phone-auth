package io.github.org4j.phoneauth;

import java.time.Instant;
import java.util.UUID;

/**
 * Sign-up, sign-in and sign-out by phone. Every refusal is a {@code GeneralException} with a {@link
 * PhoneAuthExceptionStatus}.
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

  /** For the token server: spends a ticket shown with the key it was issued for. */
  Claims takeTicket(String ticket, String key);

  /** For the token server: whether the session may refresh, and its claims now. */
  Claims checkRefresh(UUID accountId, UUID sessionId, String key);
}
