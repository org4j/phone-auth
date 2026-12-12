package io.github.org4j.phoneauth.config;

import io.github.org4j.attestation.config.AttestationAutoConfiguration;
import io.github.org4j.attestation.service.KeyAttestations;
import io.github.org4j.idempotency.Idempotency;
import io.github.org4j.otp.OtpAutoConfiguration;
import io.github.org4j.otp.OtpProperties;
import io.github.org4j.otp.OtpService;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.crypto.KeyedHash;
import io.github.org4j.phoneauth.job.DeviceChallengePurgeJob;
import io.github.org4j.phoneauth.job.RequestIdPurgeJob;
import io.github.org4j.phoneauth.mapper.PhoneAuthMapper;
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
import io.github.org4j.phoneauth.service.impl.PasswordLockout;
import io.github.org4j.phoneauth.service.impl.Passwords;
import io.github.org4j.phoneauth.service.impl.PhoneAuthImpl;
import io.github.org4j.phoneauth.service.impl.Tickets;
import io.github.org4j.valkey.ValkeyKeys;
import jakarta.persistence.EntityManagerFactory;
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
import org.springframework.data.jpa.repository.support.JpaRepositoryFactoryBean;
import org.springframework.data.repository.Repository;
import org.springframework.orm.jpa.SharedEntityManagerCreator;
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
  RequestIdPurgeJob phoneAuthRequestIdPurgeJob(PhoneAuth phoneAuth) {
    return new RequestIdPurgeJob(phoneAuth);
  }

  @Bean
  @ConditionalOnMissingBean
  AuthAccountService authAccountService(
      PhoneAuthProperties properties, BeanFactory beans, ApplicationEventPublisher events) {
    return new AuthAccountServiceImpl(
        accounts(properties, beans),
        sessions(properties, beans),
        transaction(properties, beans),
        events,
        new PhoneAuthMapper());
  }

  @Bean
  @ConditionalOnMissingBean
  AuthSessionService authSessionService(
      PhoneAuthProperties properties, BeanFactory beans, ApplicationEventPublisher events) {
    return new AuthSessionServiceImpl(
        sessions(properties, beans),
        accounts(properties, beans),
        transaction(properties, beans),
        events,
        new PhoneAuthMapper());
  }

  @Bean
  @ConditionalOnMissingBean
  AuthPhoneService authPhoneService(PhoneAuthProperties properties, BeanFactory beans) {
    return new AuthPhoneServiceImpl(
        repository(PhoneRepository.class, properties, beans), new PhoneAuthMapper());
  }

  @Bean
  @ConditionalOnMissingBean
  AuthConsentService authConsentService(PhoneAuthProperties properties, BeanFactory beans) {
    return new AuthConsentServiceImpl(repository(ConsentRepository.class, properties, beans));
  }

  @Bean
  @ConditionalOnMissingBean
  AuthDeviceKeyService authDeviceKeyService(
      PhoneAuthProperties properties, BeanFactory beans, KeyAttestations attestations) {
    return new AuthDeviceKeyServiceImpl(
        repository(DeviceKeyRepository.class, properties, beans),
        repository(DeviceChallengeRepository.class, properties, beans),
        repository(SessionSignatureRepository.class, properties, beans),
        attestations,
        new KeyedHash(properties.hashSecret()));
  }

  @Bean
  @ConditionalOnMissingBean
  DeviceChallengePurgeJob phoneAuthDeviceChallengePurgeJob(AuthDeviceKeyService deviceKeys) {
    return new DeviceChallengePurgeJob(deviceKeys);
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
        repository(PhoneRepository.class, properties, beans),
        sessions(properties, beans),
        repository(ConsentRepository.class, properties, beans),
        transaction(properties, beans),
        authAccounts,
        hash,
        new Passwords(properties.passwords()),
        new PasswordLockout(valkey, properties.passwords()),
        new Tickets(valkey, hash),
        idempotency(properties, beans, json),
        properties.requestIdLifetime(),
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

  private static AccountRepository accounts(PhoneAuthProperties properties, BeanFactory beans) {
    return repository(AccountRepository.class, properties, beans);
  }

  private static SessionRepository sessions(PhoneAuthProperties properties, BeanFactory beans) {
    return repository(SessionRepository.class, properties, beans);
  }

  private static <R extends Repository<E, I>, E, I> R repository(
      Class<R> type, PhoneAuthProperties properties, BeanFactory beans) {
    JpaRepositoryFactoryBean<R, E, I> factory = new JpaRepositoryFactoryBean<>(type);
    factory.setEntityManager(
        SharedEntityManagerCreator.createSharedEntityManager(
            beans.getBean(properties.entityManagerFactory(), EntityManagerFactory.class)));
    factory.setTransactionManager(properties.transactionManager());
    factory.setBeanFactory(beans);
    factory.afterPropertiesSet();
    return factory.getObject();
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
