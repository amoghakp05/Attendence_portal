package com.attendance.portal.repo;

import com.attendance.portal.model.Role;
import com.attendance.portal.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByUsernameIgnoreCase(String username);
    List<User> findByRoleOrderByFullNameAsc(Role role);
    long countByRole(Role role);
}
