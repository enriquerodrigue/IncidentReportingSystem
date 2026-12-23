package com.incidents.security;

import com.incidents.user.User;
import com.incidents.user.UserRepository;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Bridge between our users table and Spring Security.
 * Spring calls this during login (to compare the password hash) and our JWT filter calls it
 * on each request (so a deactivated user is locked out even if their token hasn't expired).
 */
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;

    public AppUserDetailsService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        User user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + username));

        return org.springframework.security.core.userdetails.User
                .withUsername(user.getUsername())
                .password(user.getPasswordHash())
                // "ROLE_" prefix is what hasRole("ADMIN") / @PreAuthorize("hasRole('ADMIN')") look for.
                // PASSWORD_CHANGE_REQUIRED makes PasswordChangeRequiredFilter block everything but changing it.
                .authorities(authorities(user))
                .disabled(!user.isActive())
                .build();
    }

    private static List<SimpleGrantedAuthority> authorities(User user) {
        var role = new SimpleGrantedAuthority("ROLE_" + user.getRole().name());
        return user.isMustChangePassword()
                ? List.of(role, new SimpleGrantedAuthority(PasswordChangeRequiredFilter.AUTHORITY))
                : List.of(role);
    }
}
