package com.aisecurityloganalyzer.auth.application;

import com.aisecurityloganalyzer.auth.repository.UserAccountRepository.Account;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.io.Serial;
import java.util.UUID;

public final class AccountPrincipal extends User {

    @Serial
    private static final long serialVersionUID = 1L;

    private final UUID id;
    private final long version;

    AccountPrincipal(Account account) {
        super(account.username(), account.passwordHash(), account.enabled(), true, true, true,
                account.roles().stream().map(role -> new SimpleGrantedAuthority("ROLE_" + role)).toList());
        id = account.id();
        version = account.version();
    }

    public UUID id() {
        return id;
    }

    public long version() {
        return version;
    }
}
