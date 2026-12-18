package io.github.org4j.phoneauth;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.org4j.phoneauth.model.DeviceInfo;
import org.junit.jupiter.api.Test;

class DeviceInfoTest {

  @Test
  void aLongLabelLosesTheEndOfTheModel() {
    String label = new DeviceInfo("M".repeat(200), "Android 16", "10.0.0.1").label();
    assertThat(label).hasSize(100).startsWith("MMM").endsWith(", Android 16, 10.0.0.1");
  }

  @Test
  void aLabelNeverPassesTheLimit() {
    assertThat(new DeviceInfo("M", "O".repeat(200), "10.0.0.1").label()).hasSize(100);
  }
}
