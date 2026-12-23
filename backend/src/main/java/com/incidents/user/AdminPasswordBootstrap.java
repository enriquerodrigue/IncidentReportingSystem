package com.incidents.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The starter "admin" account (migration V2) has a password that is published in the source code.
 * In a deployed environment, set ADMIN_INITIAL_PASSWORD: on startup, if that account still has the
 * published password, it is replaced with this one and the admin must choose a new password at
 * first sign-in. Once the password has been changed this does nothing.
 */
@Component
public class AdminPasswordBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminPasswordBootstrap.class);
    /** BCrypt hash inserted by V2__seed_dev_admin.sql. */
    static final String PUBLISHED_HASH = "$2a$10$brIrrM.bNbMrtstzxJqHAOlWPTd4.hFPV/Y0gZ0KnT9ydmTaXqvjG";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final String initialPassword;

    public AdminPasswordBootstrap(UserRepository users, PasswordEncoder passwordEncoder,
                                  @Value("${app.bootstrap.admin-password:}") String initialPassword) {
        this.users = users;
        this.passwordEncoder = passwordEncoder;
        this.initialPassword = initialPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (initialPassword == null || initialPassword.isBlank()) {
            return;
        }
        users.findByUsername("admin")
                .filter(admin -> PUBLISHED_HASH.equals(admin.getPasswordHash()))
                .ifPresent(admin -> {
                    admin.setPasswordHash(passwordEncoder.encode(initialPassword));
                    admin.setMustChangePassword(true);
                    users.save(admin);
                    log.info("Replaced the starter admin password (ADMIN_INITIAL_PASSWORD)");
                });
    }
}
