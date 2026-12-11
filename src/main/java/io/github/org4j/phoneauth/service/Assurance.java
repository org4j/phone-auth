package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.model.Proof;
import java.util.Locale;
import java.util.UUID;

/**
 * The level a session gets from the proof of its sign-in, whether a recovery's proof is enough, and
 * whether a sign-up's proof admits it. Without one of the app's, every session is at level 1, only
 * level 1 accounts recover, and every sign-up is admitted. What it throws refuses the step.
 */
public interface Assurance {

  /** Once the password is right, before the session opens; a notice goes in this language. */
  int level(Proof proof, UUID accountId, String phoneNumber, Locale language);

  /** Whether a recovery's proof is enough for an account of this highest level. */
  default boolean recovers(Proof proof, int highestLevel) {
    return highestLevel <= PhoneAuthConstants.FIRST_LEVEL;
  }

  /**
   * Whether a code's proof may confirm a password change or a deletion of an account of this
   * highest level.
   */
  default boolean confirms(Proof proof, int highestLevel) {
    return highestLevel <= PhoneAuthConstants.FIRST_LEVEL;
  }

  /**
   * Once the password is accepted and the number is free, before the account opens with this id.
   */
  default void admit(Proof proof, UUID accountId, String phoneNumber) {}
}
