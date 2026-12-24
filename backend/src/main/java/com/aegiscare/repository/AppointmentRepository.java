package com.aegiscare.repository;

import com.aegiscare.entity.Appointment;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

public interface AppointmentRepository extends JpaRepository<Appointment, String> {
    long countByStatus(String status);
    long countByHospitalIdAndStatus(String hospitalId, String status);

    interface Visit {
        String getId();
        String getPatientCode();
        String getDoctorName();
        String getHospital();
        String getStatus();
        String getAppointmentType();
        Instant getScheduledAt();
    }

    String SCOPE = "where (:scope is null or a.hospitalId = :scope) ";
    String ACTIVE = SCOPE + "and a.status in ('pending', 'confirmed') ";

    @Query(value = """
            select a.id as id, a.patientCode as patientCode, d.fullName as doctorName, h.name as hospital,
                   a.status as status, a.appointmentType as appointmentType, a.scheduledAt as scheduledAt
            from Appointment a left join Doctor d on d.id = a.doctorId and d.hospitalId = a.hospitalId
            left join Hospital h on h.id = a.hospitalId
            """ + ACTIVE + "order by a.scheduledAt, a.id",
            countQuery = "select count(a) from Appointment a " + ACTIVE)
    Page<Visit> schedule(@Param("scope") String scope, Pageable page);

    String CLOSED = SCOPE + "and a.status in ('completed', 'cancelled') "
            + "and (:reference = '' or a.patientCode = :reference) ";

    @Query(value = """
            select a.id as id, a.patientCode as patientCode, d.fullName as doctorName, h.name as hospital,
                   a.status as status, a.appointmentType as appointmentType, a.scheduledAt as scheduledAt
            from Appointment a left join Doctor d on d.id = a.doctorId and d.hospitalId = a.hospitalId
            left join Hospital h on h.id = a.hospitalId
            """ + CLOSED + "order by a.scheduledAt desc, a.id",
            countQuery = "select count(a) from Appointment a " + CLOSED)
    Page<Visit> history(@Param("scope") String scope, @Param("reference") String reference, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Appointment a " + SCOPE + "and a.id = :id")
    Optional<Appointment> lockVisit(@Param("scope") String scope, @Param("id") String id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from Appointment a where a.hospitalId = :hospital
              and a.status in ('pending','confirmed') and (a.doctorId = :doctor or a.patientCode = :patient)
              and a.scheduledAt > :afterStart and a.scheduledAt < :beforeEnd
            """)
    java.util.List<Appointment> overlapping(@Param("hospital") String hospital, @Param("doctor") String doctor,
                                            @Param("patient") String patient, @Param("afterStart") Instant afterStart,
                                            @Param("beforeEnd") Instant beforeEnd);
}
