package com.aegiscare.controller;

import com.aegiscare.entity.Hospital;
import com.aegiscare.security.CurrentUserService;
import com.aegiscare.security.AuditTrail;
import com.aegiscare.repository.HospitalRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/hospitals")
public class AdminHospitalController {
    private final HospitalRepository hospitals;

    private final CurrentUserService user;
    private final AuditTrail audit;

    public AdminHospitalController(AuditTrail audit, HospitalRepository hospitals, CurrentUserService user) {
        this.hospitals = hospitals;
        this.user = user;
        this.audit = audit;
    }

    public record HospitalRequest(
            @NotBlank @Size(max = 160) String name,
            @NotBlank @Size(max = 100) String city,
            @Min(0) @Max(100_000) int totalBeds,
            @Min(0) @Max(100_000) int currentOccupancy,
            @Min(0) @Max(10_000) int erCapacity,
            @Min(0) @Max(10_000) int erOccupancy,
            @Min(0) @Max(10_000) int ambulances,
            boolean hasEmergency,
            boolean hasIcu
    ) { }

    public record HospitalView(String id, String name, String city, Integer totalBeds,
                               Integer currentOccupancy, Integer erCapacity, Integer erOccupancy,
                               Integer ambulances, Boolean hasEmergency, Boolean hasIcu) { }

    @GetMapping
    public List<HospitalView> list() {
        return (user.isAdmin() ? hospitals.findAll().stream() : hospitals.findById(user.requireHospitalId()).stream()).map(AdminHospitalController::view).toList();
    }

    @PostMapping
    @org.springframework.transaction.annotation.Transactional
    @ResponseStatus(HttpStatus.CREATED)
    public HospitalView create(@Valid @RequestBody HospitalRequest request) {
        if (request.currentOccupancy() > request.totalBeds()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Current occupancy cannot exceed total bed capacity");
        }
        if (request.erOccupancy() > request.erCapacity()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ER occupancy cannot exceed ER capacity");
        }
        Hospital hospital = new Hospital();
        hospital.setName(request.name().trim());
        hospital.setCity(request.city().trim());
        hospital.setTotalBeds(request.totalBeds());
        hospital.setCurrentOccupancy(request.currentOccupancy());
        hospital.setErCapacity(request.erCapacity());
        hospital.setErOccupancy(request.erOccupancy());
        hospital.setAmbulances(request.ambulances());
        hospital.setHasEmergency(request.hasEmergency());
        hospital.setHasIcu(request.hasIcu());
        hospital = hospitals.save(hospital);
        audit.change(user.account(), hospital.getId(), "CLINIC_CREATED", hospital.getId());
        return view(hospital);
    }

    public record OccupancyRequest(
            @NotNull @Min(0) @Max(100_000) Integer currentOccupancy,
            @NotNull @Min(0) @Max(10_000) Integer erOccupancy,
            @NotNull Integer previousBeds, @NotNull Integer previousEr) { }

    @PatchMapping("/{id}/occupancy")
    @Transactional
    public HospitalView updateOccupancy(@PathVariable String id, @Valid @RequestBody OccupancyRequest request) {
        Hospital hospital = hospitals.findLockedById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hospital not found"));
        if (!request.previousBeds().equals(hospital.getCurrentOccupancy())
                || !request.previousEr().equals(hospital.getErOccupancy())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Occupancy changed. Refresh before editing again.");
        }
        if (request.currentOccupancy() > hospital.getTotalBeds() || request.erOccupancy() > hospital.getErCapacity()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Occupancy cannot exceed capacity");
        }
        hospital.setCurrentOccupancy(request.currentOccupancy());
        hospital.setErOccupancy(request.erOccupancy());
        audit.change(user.account(), hospital.getId(), "OCCUPANCY_EDITED", hospital.getId());
        return view(hospital);
    }

    private static HospitalView view(Hospital hospital) {
        return new HospitalView(hospital.getId(), hospital.getName(), hospital.getCity(), hospital.getTotalBeds(),
                hospital.getCurrentOccupancy(), hospital.getErCapacity(), hospital.getErOccupancy(),
                hospital.getAmbulances(), hospital.getHasEmergency(), hospital.getHasIcu());
    }
}
