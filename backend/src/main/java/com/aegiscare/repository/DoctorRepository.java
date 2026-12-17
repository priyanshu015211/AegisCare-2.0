package com.aegiscare.repository;

import com.aegiscare.entity.Doctor;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DoctorRepository extends JpaRepository<Doctor, String> {
    List<Doctor> findByHospitalId(String hospitalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from Doctor d where d.id = :id and (:scope is null or d.hospitalId = :scope)")
    Optional<Doctor> lockInScope(@Param("scope") String scope, @Param("id") String id);
}
