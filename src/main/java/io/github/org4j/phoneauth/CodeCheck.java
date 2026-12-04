package io.github.org4j.phoneauth;

public record CodeCheck(Flow flow, String phoneNumber, String code, String key) {

  @Override
  public String toString() {
    return "CodeCheck[flow=" + flow + "]";
  }
}
