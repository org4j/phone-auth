package io.github.org4j.phoneauth.model;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;

public record DeviceInfo(String model, String system, String address) {

  public String label() {
    String rest =
        PhoneAuthConstants.LABEL_SEPARATOR + system + PhoneAuthConstants.LABEL_SEPARATOR + address;
    int room = Math.max(0, PhoneAuthConstants.LABEL_MAX_LENGTH - rest.length());
    String label = model.substring(0, Math.min(model.length(), room)) + rest;
    return label.substring(0, Math.min(label.length(), PhoneAuthConstants.LABEL_MAX_LENGTH));
  }
}
