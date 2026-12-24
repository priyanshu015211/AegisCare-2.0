package com.aegiscare.controller;

import com.aegiscare.entity.Appointment;
import com.aegiscare.repository.AppointmentRepository;
import com.aegiscare.repository.DoctorRepository;
import com.aegiscare.repository.PatientRepository;
import com.aegiscare.security.CurrentUserService;
import com.aegiscare.security.AuditTrail;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/coordination/appointments")
public class BookingController {
    private static final Duration SLOT = Duration.ofMinutes(30);
    private final AppointmentRepository appointments;
    private final DoctorRepository doctors;
    private final PatientRepository patients;
    private final AuditTrail audit;
    private final CurrentUserService user;

    public BookingController(AuditTrail audit, AppointmentRepository appointments, DoctorRepository doctors,
                             PatientRepository patients, CurrentUserService user) {
        this.appointments = appointments;
        this.doctors = doctors;
        this.patients = patients;
        this.user = user;
        this.audit = audit;
    }

    public record Booking(@NotBlank @Size(max = 64) String patientCode,
                          @NotBlank @Size(max = 255) String doctorId,
                          @NotNull @Future Instant scheduledAt,
                          @NotNull @Pattern(regexp = "in_person|video|phone") String appointmentType) { }

    @PostMapping
    @Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> book(@Valid @RequestBody Booking request) {
        // Lock the same pair of resources in a consistent order before checking overlap.
        var doctor = doctors.lockInScope(user.hospitalScope(), request.doctorId())
                .orElseThrow(BookingController::unavailable);
        String hospitalId = doctor.getHospitalId();
        if (hospitalId == null) throw unavailable();
        var patient = patients.findLockedByPatientCodeAndHospitalId(request.patientCode().trim(), hospitalId)
                .orElseThrow(BookingController::unavailable);
        if (!"available".equals(doctor.getStatus())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Choose an available doctor");
        }
        Instant start = request.scheduledAt();
        if (!appointments.overlapping(hospitalId, doctor.getId(), patient.getPatientCode(),
                start.minus(SLOT), start.plus(SLOT)).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This time overlaps another visit. Choose a different time.");
        }
        var visit = new Appointment();
        visit.setHospitalId(hospitalId);
        visit.setPatientCode(patient.getPatientCode());
        visit.setDoctorId(doctor.getId());
        visit.setAppointmentType(request.appointmentType());
        visit.setScheduledAt(start);
        visit.setCreatedByUserId(user.userId());
        appointments.save(visit);
        audit.change(user.account(), hospitalId, "VISIT_BOOKED", visit.getId());
        return Map.of("id", visit.getId());
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Check the patient reference and doctor at this hospital");
    }
}
