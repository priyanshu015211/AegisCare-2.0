package com.aegiscare.repository;

import com.aegiscare.entity.Hospital;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface HospitalRepository extends JpaRepository<Hospital, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Hospital> findLockedById(String id);
}
