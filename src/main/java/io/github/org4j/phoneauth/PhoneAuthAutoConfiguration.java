package io.github.org4j.phoneauth;

import io.github.org4j.idempotency.Idempotency;
import io.github.org4j.otp.OtpAutoConfiguration;
import io.github.org4j.otp.OtpProperties;
import io.github.org4j.otp.OtpService;
import io.github.org4j.valkey.ValkeyKeys;
import java.time.Clock;
import java.util.List;
import javax.sql.DataSource;
import org.springframework.beans.factory.BeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.transaction.PlatformTransactionManager;
import tools.jackson.databind.json.JsonMapper;

/**
 * {@link PhoneAuth} once {@code org4j.phone-auth.schema} is set, on the app's data source and
 * transaction manager for that schema, its {@link CodeChannel}s and its {@link Assurance}.
 */
@AutoConfiguration(after = OtpAutoConfiguration.class)
@ConditionalOnProperty(prefix = PhoneAuthConstants.PROPERTIES_PREFIX, name = "schema")
@EnableConfigurationProperties(PhoneAuthProperties.class)
public class PhoneAuthAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  Assurance phoneAuthAssurance() {
    return proof -> PhoneAuthConstants.FIRST_LEVEL;
  }

  @Bean
  @ConditionalOnMissingBean
  PhoneAuth phoneAuth(
      PhoneAuthProperties properties,
      BeanFactory beans,
      OtpService otp,
      OtpProperties otpProperties,
      ValkeyKeys valkey,
      List<CodeChannel> channels,
      Assurance assurance,
      ObjectProvider<JsonMapper> json) {
    var dataSource = beans.getBean(properties.dataSource(), DataSource.class);
    var transactionManager =
        beans.getBean(properties.transactionManager(), PlatformTransactionManager.class);
    var hash = new KeyedHash(properties.hashSecret());
    return new DefaultPhoneAuth(
        otp,
        otpProperties.ttl(),
        channels,
        assurance,
        new Store(properties.schema(), dataSource, transactionManager),
        hash,
        new Passwords(properties.passwords()),
        new PasswordLockout(valkey, properties.passwords()),
        new Tickets(valkey, hash),
        new Idempotency(
            properties.schema(),
            PhoneAuthConstants.REQUEST_TABLE,
            dataSource,
            transactionManager,
            json.getIfAvailable(JsonMapper::shared),
            properties.requestIdLifetime(),
            null,
            Clock.systemUTC()));
  }
}
