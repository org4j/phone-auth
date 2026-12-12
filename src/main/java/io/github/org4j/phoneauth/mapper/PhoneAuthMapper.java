package io.github.org4j.phoneauth.mapper;

import io.github.org4j.phoneauth.entity.Account;
import io.github.org4j.phoneauth.entity.Phone;
import io.github.org4j.phoneauth.entity.Session;
import java.util.Locale;

public final class PhoneAuthMapper {

  private PhoneAuthMapper() {}

  public static io.github.org4j.phoneauth.model.Account account(Account account) {
    return new io.github.org4j.phoneauth.model.Account(
        account.getId(), Locale.forLanguageTag(account.getLanguage()), account.getHighestLevel());
  }

  public static io.github.org4j.phoneauth.model.Session session(Session session) {
    return new io.github.org4j.phoneauth.model.Session(
        session.getId(), session.getAccountId(), session.getPhoneId(), session.getLevel());
  }

  public static io.github.org4j.phoneauth.model.Phone phone(Phone phone) {
    return new io.github.org4j.phoneauth.model.Phone(
        phone.getId(), phone.getAccountId(), phone.getKeyThumbprint(), phone.getDeviceId());
  }
}
