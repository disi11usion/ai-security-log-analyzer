package com.aisecurityloganalyzer.auth.application;

import com.aisecurityloganalyzer.auth.repository.UserAccountRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

@Component
class AdminBootstrap implements ApplicationRunner {

    private static final Logger LOGGER = LoggerFactory.getLogger(AdminBootstrap.class);
    private static final Pattern USERNAME = Pattern.compile("[a-zA-Z0-9][a-zA-Z0-9._-]{0,63}");

    private final Environment environment;
    private final UserAccountRepository accounts;
    private final PasswordEncoder encoder;

    AdminBootstrap(Environment environment, UserAccountRepository accounts, PasswordEncoder encoder) {
        this.environment = environment;
        this.accounts = accounts;
        this.encoder = encoder;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = environment.getProperty("AUTH_BOOTSTRAP_USERNAME", "");
        String password = environment.getProperty("AUTH_BOOTSTRAP_PASSWORD", "");
        if (username.isEmpty() && password.isEmpty()) {
            return;
        }
        int passwordBytes = password.getBytes(StandardCharsets.UTF_8).length;
        if (!USERNAME.matcher(username).matches() || password.isBlank() || passwordBytes < 12 || passwordBytes > 72) {
            throw new IllegalStateException("Initial admin requires a valid username and a 12–72 byte UTF-8 password");
        }

        if (accounts.createInitialAdmin(username, encoder.encode(password))) {
            LOGGER.info("Local administrator was initialized");
        }
    }
}
