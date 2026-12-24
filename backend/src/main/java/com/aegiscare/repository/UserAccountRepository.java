package com.aegiscare.repository;

import com.aegiscare.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import com.aegiscare.security.UserRole;

public interface UserAccountRepository extends JpaRepository<UserAccount, String> {
    Optional<UserAccount> findByEmailIgnoreCase(String email);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserAccount> findLockedById(String id);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<UserAccount> findLockedByEmailIgnoreCase(String email);
    List<UserAccount> findByHospitalIdOrderByCreatedAtDesc(String hospitalId);
    boolean existsByEmailIgnoreCase(String email);
    List<UserAccount> findAllByOrderByCreatedAtDesc();
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    List<UserAccount> findByRoleAndEnabledTrueOrderById(UserRole role);
}
