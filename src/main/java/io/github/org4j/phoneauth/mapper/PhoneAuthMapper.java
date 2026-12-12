package io.github.org4j.phoneauth.mapper;

import io.github.org4j.phoneauth.entity.Account;
import io.github.org4j.phoneauth.entity.Phone;
import io.github.org4j.phoneauth.entity.Session;
import io.github.org4j.phoneauth.model.AccountDto;
import io.github.org4j.phoneauth.model.PhoneDto;
import io.github.org4j.phoneauth.model.SessionDto;
import java.util.Locale;

public final class PhoneAuthMapper {

  public AccountDto toAccountDto(Account account) {
    return new AccountDto(
        account.getId(), Locale.forLanguageTag(account.getLanguage()), account.getHighestLevel());
  }

  public SessionDto toSessionDto(Session session) {
    return new SessionDto(
        session.getId(), session.getAccountId(), session.getPhoneId(), session.getLevel());
  }

  public PhoneDto toPhoneDto(Phone phone) {
    return new PhoneDto(
        phone.getId(), phone.getAccountId(), phone.getKeyThumbprint(), phone.getDeviceId());
  }
}
