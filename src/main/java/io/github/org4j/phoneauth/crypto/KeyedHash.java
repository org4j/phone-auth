package io.github.org4j.phoneauth.crypto;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.SneakyThrows;

public final class KeyedHash {

  private final SecretKeySpec key;

  public KeyedHash(String secret) {
    key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), PhoneAuthConstants.KEYED_HASH);
  }

  @SneakyThrows
  public String of(String value) {
    Mac mac = Mac.getInstance(PhoneAuthConstants.KEYED_HASH);
    mac.init(key);
    return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
  }
}
