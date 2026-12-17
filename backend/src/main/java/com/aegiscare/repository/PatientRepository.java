package com.aegiscare.repository;

import com.aegiscare.entity.Patient;
import org.springframework.data.jpa.repository.JpaRepository;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;

public interface PatientRepository extends JpaRepository<Patient, String> {
    Optional<Patient> findByPatientCode(String patientCode);
    Optional<Patient> findByPatientCodeAndHospitalId(String patientCode, String hospitalId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Patient> findLockedByPatientCodeAndHospitalId(String patientCode, String hospitalId);
}
