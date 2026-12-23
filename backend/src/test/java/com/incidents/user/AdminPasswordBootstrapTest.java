package com.incidents.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

class AdminPasswordBootstrapTest {

    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);

    private User admin(String hash) {
        return new User("admin", "admin@incidents.local", hash, "System Administrator", Role.ADMIN);
    }

    @Test
    void replacesThePublishedPasswordAndForcesAChange() {
        User admin = admin(AdminPasswordBootstrap.PUBLISHED_HASH);
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));

        new AdminPasswordBootstrap(users, encoder, "S3cure-initial-pass").run(null);

        assertThat(encoder.matches("S3cure-initial-pass", admin.getPasswordHash())).isTrue();
        assertThat(admin.isMustChangePassword()).isTrue();
        verify(users).save(admin);
    }

    @Test
    void leavesAChangedPasswordAlone() {
        User admin = admin(encoder.encode("someone-already-changed-it"));
        when(users.findByUsername("admin")).thenReturn(Optional.of(admin));

        new AdminPasswordBootstrap(users, encoder, "S3cure-initial-pass").run(null);

        assertThat(encoder.matches("someone-already-changed-it", admin.getPasswordHash())).isTrue();
        verify(users, never()).save(any());
    }

    @Test
    void doesNothingWithoutAConfiguredPassword() {
        new AdminPasswordBootstrap(users, encoder, "").run(null);
        verify(users, never()).findByUsername(any());
    }

    @Test
    void publishedHashMatchesTheSeedMigration() throws Exception {
        String v2 = new String(getClass().getResourceAsStream("/db/migration/V2__seed_dev_admin.sql").readAllBytes());
        assertThat(v2).contains(AdminPasswordBootstrap.PUBLISHED_HASH);
    }
}
