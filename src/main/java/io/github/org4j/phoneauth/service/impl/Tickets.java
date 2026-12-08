package io.github.org4j.phoneauth.service.impl;

import io.github.org4j.error.exception.GeneralException;
import io.github.org4j.phoneauth.constant.PhoneAuthConstants;
import io.github.org4j.phoneauth.enums.PhoneAuthExceptionStatus;
import io.github.org4j.phoneauth.model.Ticket;
import io.github.org4j.phoneauth.repository.Store;
import io.github.org4j.valkey.ValkeyKeys;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/** Single-use tickets for the token server; only their keyed hash is kept, with the session. */
public final class Tickets {

  private static final SecureRandom RANDOM = new SecureRandom();

  private final ValkeyKeys valkey;
  private final KeyedHash hash;

  public Tickets(ValkeyKeys valkey, KeyedHash hash) {
    this.valkey = valkey;
    this.hash = hash;
  }

  Ticket issue(Store.Session session) {
    byte[] bytes = new byte[PhoneAuthConstants.TICKET_BYTES];
    RANDOM.nextBytes(bytes);
    String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    valkey.put(
        PhoneAuthConstants.TICKET,
        hash.of(ticket),
        session.id() + PhoneAuthConstants.SEPARATOR + session.key(),
        PhoneAuthConstants.TICKET_LIFETIME);
    return new Ticket(
        ticket, Instant.now().plus(PhoneAuthConstants.TICKET_LIFETIME), session.level());
  }

  // Read and deleted in one step: a ticket works once, whatever the key it is shown with.
  UUID take(String ticket, String key) {
    String expected = PhoneAuthConstants.SEPARATOR + key;
    return valkey
        .take(PhoneAuthConstants.TICKET, hash.of(ticket))
        .filter(kept -> kept.endsWith(expected))
        .map(kept -> UUID.fromString(kept.substring(0, kept.length() - expected.length())))
        .orElseThrow(() -> new GeneralException(PhoneAuthExceptionStatus.SESSION_INVALID));
  }
}
