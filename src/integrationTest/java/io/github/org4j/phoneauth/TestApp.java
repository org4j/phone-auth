package io.github.org4j.phoneauth;

import io.github.org4j.persistence.EnableModulePersistence;
import io.github.org4j.phoneauth.model.Code;
import io.github.org4j.phoneauth.service.Assurance;
import io.github.org4j.phoneauth.service.CodeChannel;
import java.util.ArrayList;
import java.util.List;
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
    entities = TestApp.class)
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
  Recording taf() {
    return new Recording("taf");
  }

  @Bean
  Recording sms() {
    return new Recording("sms");
  }

  // A code through "taf" proves more, so its sessions are level 2.
  @Bean
  Assurance assurance() {
    return proof -> proof.channel().equals("taf") ? 2 : 1;
  }
}
