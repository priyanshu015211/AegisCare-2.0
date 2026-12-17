package com.aegiscare.repository;

import com.aegiscare.entity.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppointmentRepository extends JpaRepository<Appointment, String> {
    long countByStatus(String status);
    long countByHospitalIdAndStatus(String hospitalId, String status);
}
