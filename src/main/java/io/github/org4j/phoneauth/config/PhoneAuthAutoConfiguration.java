package io.github.org4j.phoneauth.config;

import io.github.org4j.attestation.config.AttestationAutoConfiguration;
import io.github.org4j.attestation.service.KeyAttestations;
import io.github.org4j.idempotency.Idempotency;
import io.github.org4j.otp.OtpAutoConfiguration;
import io.github.org4j.otp.OtpProperties;
import io.github.org4j.otp.OtpService;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.crypto.KeyedHash;
import io.github.org4j.phoneauth.property.PhoneAuthProperties;
import io.github.org4j.phoneauth.repository.AccountRepository;
import io.github.org4j.phoneauth.repository.ConsentRepository;
import io.github.org4j.phoneauth.repository.DeviceChallengeRepository;
import io.github.org4j.phoneauth.repository.DeviceKeyRepository;
import io.github.org4j.phoneauth.repository.PhoneRepository;
import io.github.org4j.phoneauth.repository.SessionRepository;
import io.github.org4j.phoneauth.repository.SessionSignatureRepository;
import io.github.org4j.phoneauth.service.Assurance;
import io.github.org4j.phoneauth.service.AuthAccountService;
import io.github.org4j.phoneauth.service.AuthConsentService;
import io.github.org4j.phoneauth.service.AuthDeviceKeyService;
import io.github.org4j.phoneauth.service.AuthPhoneService;
import io.github.org4j.phoneauth.service.AuthSessionService;
import io.github.org4j.phoneauth.service.CodeChannel;
import io.github.org4j.phoneauth.service.PhoneAuth;
import io.github.org4j.phoneauth.service.impl.AuthAccountServiceImpl;
import io.github.org4j.phoneauth.service.impl.AuthConsentServiceImpl;
import io.github.org4j.phoneauth.service.impl.AuthDeviceKeyServiceImpl;
import io.github.org4j.phoneauth.service.impl.AuthPhoneServiceImpl;
import io.github.org4j.phoneauth.service.impl.AuthSessionServiceImpl;
import io.github.org4j.phoneauth.service.impl.DeviceChallengePurge;
import io.github.org4j.phoneauth.service.impl.PasswordLockout;
import io.github.org4j.phoneauth.service.impl.Passwords;
import io.github.org4j.phoneauth.service.impl.PhoneAuthImpl;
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
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@AutoConfiguration(after = {OtpAutoConfiguration.class, AttestationAutoConfiguration.class})
@ConditionalOnProperty(prefix = PhoneAuthConstants.PROPERTIES_PREFIX, name = "schema")
@EnableConfigurationProperties(PhoneAuthProperties.class)
public class PhoneAuthAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  Assurance phoneAuthAssurance() {
    return (proof, accountId, phoneNumber, language) -> PhoneAuthConstants.FIRST_LEVEL;
  }

  @Bean
  @ConditionalOnMissingBean
  RequestIdPurge phoneAuthRequestIdPurge(
      PhoneAuthProperties properties, BeanFactory beans, ObjectProvider<JsonMapper> json) {
    return new RequestIdPurge(idempotency(properties, beans, json), properties.requestIdLifetime());
  }

  @Bean
  @ConditionalOnMissingBean
  AuthAccountService authAccountService(
      PhoneAuthProperties properties, BeanFactory beans, ApplicationEventPublisher events) {
    return new AuthAccountServiceImpl(
        accounts(properties, beans),
        sessions(properties, beans),
        transaction(properties, beans),
        events);
  }

  @Bean
  @ConditionalOnMissingBean
  AuthSessionService authSessionService(
      PhoneAuthProperties properties, BeanFactory beans, ApplicationEventPublisher events) {
    return new AuthSessionServiceImpl(
        sessions(properties, beans),
        accounts(properties, beans),
        transaction(properties, beans),
        events);
  }

  @Bean
  @ConditionalOnMissingBean
  AuthPhoneService authPhoneService(PhoneAuthProperties properties, BeanFactory beans) {
    return new AuthPhoneServiceImpl(
        new PhoneRepository(properties.schema(), dataSource(properties, beans)));
  }

  @Bean
  @ConditionalOnMissingBean
  AuthConsentService authConsentService(PhoneAuthProperties properties, BeanFactory beans) {
    return new AuthConsentServiceImpl(
        new ConsentRepository(properties.schema(), dataSource(properties, beans)));
  }

  @Bean
  @ConditionalOnMissingBean
  AuthDeviceKeyService authDeviceKeyService(
      PhoneAuthProperties properties, BeanFactory beans, KeyAttestations attestations) {
    return new AuthDeviceKeyServiceImpl(
        new DeviceKeyRepository(properties.schema(), dataSource(properties, beans)),
        challenges(properties, beans),
        new SessionSignatureRepository(properties.schema(), dataSource(properties, beans)),
        attestations,
        new KeyedHash(properties.hashSecret()));
  }

  @Bean
  @ConditionalOnMissingBean
  DeviceChallengePurge phoneAuthDeviceChallengePurge(
      PhoneAuthProperties properties, BeanFactory beans) {
    return new DeviceChallengePurge(challenges(properties, beans));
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
      AuthAccountService authAccounts,
      ObjectProvider<JsonMapper> json,
      ApplicationEventPublisher events) {
    KeyedHash hash = new KeyedHash(properties.hashSecret());
    return new PhoneAuthImpl(
        otp,
        otpProperties.ttl(),
        channels,
        assurance,
        accounts(properties, beans),
        new PhoneRepository(properties.schema(), dataSource(properties, beans)),
        sessions(properties, beans),
        new ConsentRepository(properties.schema(), dataSource(properties, beans)),
        transaction(properties, beans),
        authAccounts,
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

  private static DeviceChallengeRepository challenges(
      PhoneAuthProperties properties, BeanFactory beans) {
    return new DeviceChallengeRepository(properties.schema(), dataSource(properties, beans));
  }

  private static AccountRepository accounts(PhoneAuthProperties properties, BeanFactory beans) {
    return new AccountRepository(properties.schema(), dataSource(properties, beans));
  }

  private static SessionRepository sessions(PhoneAuthProperties properties, BeanFactory beans) {
    return new SessionRepository(properties.schema(), dataSource(properties, beans));
  }

  private static TransactionTemplate transaction(
      PhoneAuthProperties properties, BeanFactory beans) {
    return new TransactionTemplate(transactionManager(properties, beans));
  }

  private static DataSource dataSource(PhoneAuthProperties properties, BeanFactory beans) {
    return beans.getBean(properties.dataSource(), DataSource.class);
  }

  private static PlatformTransactionManager transactionManager(
      PhoneAuthProperties properties, BeanFactory beans) {
    return beans.getBean(properties.transactionManager(), PlatformTransactionManager.class);
  }
}
