package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.model.Proof;

/**
 * The level a session gets from the proof of its sign-in, and whether a recovery's proof is enough.
 * Without one of the app's, every session is at level 1, and only level 1 accounts recover.
 */
public interface Assurance {

  int level(Proof proof);

  /** Whether a recovery's proof is enough for an account of this highest level. */
  default boolean recovers(Proof proof, int highestLevel) {
    return highestLevel <= PhoneAuthConstants.FIRST_LEVEL;
  }
}
