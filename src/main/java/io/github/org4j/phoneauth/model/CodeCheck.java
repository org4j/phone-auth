package io.github.org4j.phoneauth.model;

import io.github.org4j.phoneauth.enums.Flow;

public record CodeCheck(Flow flow, String phoneNumber, String code, String key) {

  @Override
  public String toString() {
    return "CodeCheck[flow=" + flow + "]";
  }
}
