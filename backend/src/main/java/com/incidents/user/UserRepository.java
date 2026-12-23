package com.incidents.user;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

import java.util.Optional;

/**
 * Spring Data writes the SQL for these from the method names, e.g.
 * findByUsername -> SELECT ... FROM users WHERE username = ?
 */
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByUsername(String username);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    Optional<User> findByEmailIgnoreCase(String email);

    /** Everyone, sorted, with their supervisor loaded in the same query. */
    @EntityGraph(attributePaths = "supervisor")
    List<User> findAllByOrderByUsernameAsc();

    @EntityGraph(attributePaths = "supervisor")
    Optional<User> findWithSupervisorByUsername(String username);

    /** e.g. every active admin, for notification emails */
    List<User> findAllByRoleAndActiveTrue(Role role);

    long countByRoleAndActiveTrue(Role role);

    /** How many officers report to this supervisor */
    long countBySupervisor_Id(Long supervisorId);
}
