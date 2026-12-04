package io.github.org4j.phoneauth.config;

import io.github.org4j.idempotency.Idempotency;
import io.github.org4j.otp.OtpAutoConfiguration;
import io.github.org4j.otp.OtpProperties;
import io.github.org4j.otp.OtpService;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.property.PhoneAuthProperties;
import io.github.org4j.phoneauth.repository.Store;
import io.github.org4j.phoneauth.service.Assurance;
import io.github.org4j.phoneauth.service.CodeChannel;
import io.github.org4j.phoneauth.service.PhoneAuth;
import io.github.org4j.phoneauth.service.impl.DefaultPhoneAuth;
import io.github.org4j.phoneauth.service.impl.KeyedHash;
import io.github.org4j.phoneauth.service.impl.PasswordLockout;
import io.github.org4j.phoneauth.service.impl.Passwords;
import io.github.org4j.phoneauth.service.impl.RequestIdPurge;
import io.github.org4j.phoneauth.service.impl.Tickets;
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
import org.springframework.context.ApplicationEventPublisher;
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

  // The idempotency table's own instance, not a bean: an app may have its own Idempotency beans.
  @Bean
  @ConditionalOnMissingBean
  RequestIdPurge phoneAuthRequestIdPurge(
      PhoneAuthProperties properties, BeanFactory beans, ObjectProvider<JsonMapper> json) {
    return new RequestIdPurge(idempotency(properties, beans, json), properties.requestIdLifetime());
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
      ObjectProvider<JsonMapper> json,
      ApplicationEventPublisher events) {
    var hash = new KeyedHash(properties.hashSecret());
    return new DefaultPhoneAuth(
        otp,
        otpProperties.ttl(),
        channels,
        assurance,
        new Store(
            properties.schema(),
            dataSource(properties, beans),
            transactionManager(properties, beans)),
        hash,
        new Passwords(properties.passwords()),
        new PasswordLockout(valkey, properties.passwords()),
        new Tickets(valkey, hash),
        idempotency(properties, beans, json),
        events,
        properties.testNumbers(),
        properties.testCode());
  }

  private static Idempotency idempotency(
      PhoneAuthProperties properties, BeanFactory beans, ObjectProvider<JsonMapper> json) {
    return new Idempotency(
        properties.schema(),
        PhoneAuthConstants.REQUEST_TABLE,
        dataSource(properties, beans),
        transactionManager(properties, beans),
        json.getIfAvailable(JsonMapper::shared),
        properties.requestIdLifetime(),
        null,
        Clock.systemUTC());
  }

  private static DataSource dataSource(PhoneAuthProperties properties, BeanFactory beans) {
    return beans.getBean(properties.dataSource(), DataSource.class);
  }

  private static PlatformTransactionManager transactionManager(
      PhoneAuthProperties properties, BeanFactory beans) {
    return beans.getBean(properties.transactionManager(), PlatformTransactionManager.class);
  }
}
