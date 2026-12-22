package com.aegiscare.controller;

import com.aegiscare.entity.Doctor;
import com.aegiscare.security.CurrentUserService;
import com.aegiscare.repository.DoctorRepository;
import com.aegiscare.repository.HospitalRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/admin/doctors")
public class AdminDoctorController {
    private final DoctorRepository doctors;
    private final HospitalRepository hospitals;

    private final CurrentUserService user;

    public AdminDoctorController(DoctorRepository doctors, HospitalRepository hospitals, CurrentUserService user) {
        this.user = user;
        this.doctors = doctors;
        this.hospitals = hospitals;
    }

    public record Entry(@NotBlank @Size(max = 120) String fullName, @NotBlank @Size(max = 100) String specialty,
                        @NotBlank @Size(max = 100) String department, @NotBlank @Size(max = 255) String hospitalId) { }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> add(@Valid @RequestBody Entry entry) {
        if ((!user.isAdmin() && !user.requireHospitalId().equals(entry.hospitalId()))
                || !hospitals.existsById(entry.hospitalId())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Select an existing hospital");
        }
        var doctor = new Doctor();
        doctor.setFullName(entry.fullName().trim());
        doctor.setSpecialty(entry.specialty().trim());
        doctor.setDepartment(entry.department().trim());
        doctor.setHospitalId(entry.hospitalId());
        return Map.of("id", doctors.save(doctor).getId());
    }
}
