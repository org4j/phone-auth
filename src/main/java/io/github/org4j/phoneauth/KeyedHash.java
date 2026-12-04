package io.github.org4j.phoneauth;

import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.SneakyThrows;

/** Numbers, requests and tickets are kept and searched only as this keyed hash. */
final class KeyedHash {

  private final SecretKeySpec key;

  KeyedHash(String secret) {
    key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), PhoneAuthConstants.KEYED_HASH);
  }

  // Every JDK has HmacSHA256, and any non-empty key fits it.
  @SneakyThrows
  String of(String value) {
    var mac = Mac.getInstance(PhoneAuthConstants.KEYED_HASH);
    mac.init(key);
    return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
  }
}
