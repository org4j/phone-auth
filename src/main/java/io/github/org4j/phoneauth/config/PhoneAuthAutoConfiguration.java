package io.github.org4j.phoneauth.config;

import io.github.org4j.otp.OtpAutoConfiguration;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.property.PhoneAuthProperties;
import io.github.org4j.phoneauth.service.Assurance;
import io.github.org4j.phoneauth.service.CodeChannel;
import io.github.org4j.phoneauth.service.PhoneAuth;
import io.github.org4j.phoneauth.service.impl.PhoneAuthServiceConfiguration;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * {@link PhoneAuth} once {@code org4j.phone-auth.schema} is set, on the app's data source and
 * transaction manager for that schema, its {@link CodeChannel}s and its {@link Assurance}.
 */
@AutoConfiguration(after = OtpAutoConfiguration.class)
@ConditionalOnProperty(prefix = PhoneAuthConstants.PROPERTIES_PREFIX, name = "schema")
@EnableConfigurationProperties(PhoneAuthProperties.class)
@Import(PhoneAuthServiceConfiguration.class)
public class PhoneAuthAutoConfiguration {

  @Bean
  @ConditionalOnMissingBean
  Assurance phoneAuthAssurance() {
    return (proof, accountId, phoneNumber, language) -> PhoneAuthConstants.FIRST_LEVEL;
  }
}
