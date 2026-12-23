package com.incidents.auth.reset;

import com.incidents.user.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    /** Retires every still-open link for this user (used when a new link is issued or a reset succeeds). */
    // flush: write pending changes before the bulk update; clear: drop cached entities it may have made stale
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update PasswordResetToken t set t.usedAt = :now where t.user = :user and t.usedAt is null")
    int invalidateOpenTokens(@Param("user") User user, @Param("now") LocalDateTime now);
}
