package io.github.org4j.phoneauth.property;

import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import java.util.Set;
import org.hibernate.validator.constraints.time.DurationMax;
import org.hibernate.validator.constraints.time.DurationMin;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

/**
 * Where the accounts live and how passwords are kept.
 *
 * @param schema the app's schema that includes {@code db/changelog/platform-phone-auth.yaml}
 * @param dataSource the name of the app's data source bean for that schema
 * @param transactionManager the name of the app's JPA transaction manager bean for that schema
 * @param entityManagerFactory the name of the app's entity manager factory bean for that schema; it
 *     names {@code io.github.org4j.phoneauth.entity.Account} among its entities
 * @param hashSecret the key of the hash that numbers, requests and tickets are kept as
 * @param requestIdLifetime how long a request id answers a repeat with the first answer
 * @param passwords the Argon2id parameters and the lockout of wrong passwords
 * @param testNumbers numbers that take {@code testCode}, get no message and stay at level 1
 * @param testCode the code every test number takes
 */
@Validated
@ConfigurationProperties(PhoneAuthConstants.PROPERTIES_PREFIX)
public record PhoneAuthProperties(
    @NotBlank String schema,
    @NotBlank String dataSource,
    @NotBlank String transactionManager,
    @NotBlank String entityManagerFactory,
    @NotBlank String hashSecret,
    @NotNull @DurationMin(hours = 1) @DefaultValue("24h") Duration requestIdLifetime,
    @NotNull @Valid @DefaultValue Passwords passwords,
    @DefaultValue Set<String> testNumbers,
    @Nullable String testCode) {

  public PhoneAuthProperties {
    if (!testNumbers.isEmpty() && (testCode == null || testCode.isBlank())) {
      throw new IllegalArgumentException(PhoneAuthConstants.TEST_CODE_MISSING);
    }
  }

  @Override
  public String toString() {
    return "PhoneAuthProperties[schema=" + schema + ", hashSecret=****]";
  }

  /**
   * Argon2id's parameters, never below OWASP's minimum, and the lockout.
   *
   * @param memoryMib memory per hash, in MiB
   * @param passes passes over the memory
   * @param parallelism threads per hash
   * @param wrongAllowed wrong passwords in a row before sign-in locks
   * @param lockout how long sign-in stays locked
   */
  public record Passwords(
      @Min(19) @Max(256) @DefaultValue("19") int memoryMib,
      @Min(2) @Max(10) @DefaultValue("2") int passes,
      @Min(1) @Max(8) @DefaultValue("1") int parallelism,
      @Min(3) @Max(10) @DefaultValue("5") int wrongAllowed,
      @NotNull @DurationMin(minutes = 5) @DurationMax(minutes = 60) @DefaultValue("15m")
          Duration lockout) {}
}
