package io.github.org4j.phoneauth.model;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;

/** The phone that asks, as it says it is, and where it calls from. */
public record Device(String model, String system, String address) {

  /** Model, system and address in one line no longer than a code's message allows. */
  public String label() {
    String rest =
        PhoneAuthConstants.LABEL_SEPARATOR + system + PhoneAuthConstants.LABEL_SEPARATOR + address;
    int room = Math.max(0, PhoneAuthConstants.LABEL_MAX_LENGTH - rest.length());
    String label = model.substring(0, Math.min(model.length(), room)) + rest;
    return label.substring(0, Math.min(label.length(), PhoneAuthConstants.LABEL_MAX_LENGTH));
  }
}
