package io.github.org4j.phoneauth.service;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.model.Proof;
import java.util.Locale;
import java.util.UUID;

public interface Assurance {

  int level(Proof proof, UUID accountId, String phoneNumber, Locale language);

  default boolean recovers(Proof proof, int highestLevel) {
    return highestLevel <= PhoneAuthConstants.FIRST_LEVEL;
  }

  default boolean confirms(Proof proof, int highestLevel) {
    return highestLevel <= PhoneAuthConstants.FIRST_LEVEL;
  }

  default void admit(Proof proof, UUID accountId, String phoneNumber) {}
}
