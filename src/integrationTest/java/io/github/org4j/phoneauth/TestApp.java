package io.github.org4j.phoneauth;

import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.persistence.EnableModulePersistence;
import io.github.org4j.phoneauth.entity.Account;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.model.Code;
import io.github.org4j.phoneauth.model.Proof;
import io.github.org4j.phoneauth.service.Assurance;
import io.github.org4j.phoneauth.service.CodeChannel;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.annotation.EnableTransactionManagement;

/** An app with its own schema, two channels that keep what they send, and a level rule. */
@Configuration(proxyBeanMethods = false)
@EnableAutoConfiguration
@EnableTransactionManagement
@EnableModulePersistence(
    schema = "auth",
    prefix = "app.db.auth",
    changelog = "db/changelog/auth.yaml",
    entities = Account.class)
class TestApp {

  static final class Recording implements CodeChannel {

    final List<Code> sent = new ArrayList<>();
    final AtomicBoolean down = new AtomicBoolean();
    private final String name;

    Recording(String name) {
      this.name = name;
    }

    @Override
    public String name() {
      return name;
    }

    @Override
    public void send(Code code) {
      if (down.get()) {
        throw new IllegalStateException("down");
      }
      sent.add(code);
    }

    Code last() {
      return sent.getLast();
    }
  }

  @Bean
  Recording strong() {
    return new Recording("strong");
  }

  @Bean
  Recording basic() {
    return new Recording("basic");
  }

  // A code through "strong" proves more, so its sessions are level 2; it admits no sign-up.
  @Bean
  Assurance assurance() {
    return new Assurance() {
      @Override
      public int level(Proof proof, UUID accountId, String phoneNumber, Locale language) {
        return proof.channel().equals("strong") ? 2 : 1;
      }

      @Override
      public boolean recovers(Proof proof, int highestLevel) {
        return highestLevel <= (proof.channel().equals("strong") ? 2 : 1);
      }

      @Override
      public boolean confirms(Proof proof, int highestLevel) {
        return highestLevel <= 1 || proof.channel().equals("strong");
      }

      @Override
      public void admit(Proof proof, UUID accountId, String phoneNumber) {
        if (proof.channel().equals("strong")) {
          throw new GeneralException(PhoneAuthExceptionStatus.LEVEL_TOO_LOW);
        }
      }
    };
  }
}
