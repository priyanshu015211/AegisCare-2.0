package com.aegiscare.security;

import com.aegiscare.entity.Appointment;
import com.aegiscare.entity.Hospital;
import com.aegiscare.entity.TriageSession;
import com.aegiscare.entity.UserAccount;
import com.aegiscare.repository.AppointmentRepository;
import com.aegiscare.repository.HospitalRepository;
import com.aegiscare.repository.TriageSessionRepository;
import com.aegiscare.repository.UserAccountRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class WorkflowIntegrationTest {
    private static final String API = "/api/v1/";
    private static final String REVIEWS = API + "emergency/reviews/";
    private static final String VISITS = API + "coordination/appointments";
    private static final MediaType JSON = MediaType.APPLICATION_JSON;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserAccountRepository accounts;
    @Autowired HospitalRepository hospitals;
    @Autowired TriageSessionRepository sessions;
    @Autowired AppointmentRepository visits;

    private String local;
    private String remote;
    private UserAccount clinician;
    private UserAccount coordinator;
    private UserAccount admin;

    @BeforeEach
    void fixtures() {
        local = facility("Local");
        remote = facility("Remote");
        admin = accounts.findByEmailIgnoreCase("admin@test.aegiscare.local").orElseThrow();
        clinician = staff(UserRole.CLINICIAN);
        coordinator = staff(UserRole.COORDINATOR);
    }

    private String facility(String name) {
        var hospital = new Hospital();
        hospital.setName(name);
        hospital.setTotalBeds(50);
        hospital.setErCapacity(6);
        return hospitals.save(hospital).getId();
    }

    private UserAccount staff(UserRole role) {
        var user = new UserAccount();
        user.setEmail(role.name() + "@workflow.example");
        user.setFullName("Synthetic " + role.name());
        user.setPasswordHash("unused");
        user.setRole(role);
        user.setHospitalId(local);
        user.setEnabled(true);
        return accounts.save(user);
    }

    private RequestPostProcessor as(UserAccount user) {
        return jwt().jwt(token -> token.claim("userId", user.getId()))
                .authorities(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
    }

    private TriageSession sample(String hospital, String code, int score) {
        var record = new TriageSession();
        record.setPatientCode(code);
        record.setHospitalId(hospital);
        record.setRiskScore(score);
        record.setSeverity(score >= 85 ? "critical" : "medium");
        record.setStatus(score >= 85 ? "escalated" : "active");
        return sessions.save(record);
    }

    private Appointment visit(String hospital) {
        var visit = new Appointment();
        visit.setHospitalId(hospital);
        visit.setPatientCode("EXAMPLE");
        visit.setScheduledAt(Instant.now());
        return visits.save(visit);
    }

    @Test
    void totalsAndPagesGoBeyondOldLimitsAndExcludeOtherHospitals() throws Exception {
        for (int i = 0; i < 31; i++) {
            sample(local, "DEMO-" + i, i < 13 ? 70 : 40);
            visit(local);
        }
        sample(remote, "OUTSIDE", 96);
        visit(remote);
        mvc.perform(get(API + "dashboard/summary").with(as(clinician)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total_sessions").value(31))
                .andExpect(jsonPath("$.risk_distribution.medium").value(31))
                .andExpect(jsonPath("$.active_emergencies").value(13))
                .andExpect(jsonPath("$.recent_activity.length()").value(8))
                .andExpect(jsonPath("$.priority_cases.length()").value(3));
        mvc.perform(get(API + "coordination/summary").with(as(clinician)))
                .andExpect(jsonPath("$.active_emergencies").value(13))
                .andExpect(jsonPath("$.pending_appointments").value(31));
        mvc.perform(post(REVIEWS + "search").with(as(clinician)).contentType(JSON)
                        .content("{\"page\":1,\"state\":\"open\",\"query\":\"demo\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(13))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.items[0].hospital").value("Local"));
        mvc.perform(post(REVIEWS + "search").with(as(clinician)).contentType(JSON)
                        .content("{\"state\":\"waiting\",\"query\":\"OUTSIDE\"}"))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void reviewRequiresInScopeClinicianAndAnOrderedTransition() throws Exception {
        var localCase = sample(local, "SYNTH-1", 90);
        String path = REVIEWS + localCase.getId();
        String other = REVIEWS + sample(remote, "SYNTH-2", 90).getId();
        String ack = "{\"status\":\"acknowledged\"}";
        String resolve = "{\"status\":\"resolved\"}";
        mvc.perform(patch(other).with(as(clinician)).contentType(JSON).content(ack))
                .andExpect(status().isNotFound());
        mvc.perform(patch(path).with(as(coordinator)).contentType(JSON).content(ack))
                .andExpect(status().isForbidden());
        mvc.perform(patch(path).with(as(clinician)).contentType(JSON).content(resolve))
                .andExpect(status().isConflict());
        mvc.perform(patch(path).with(as(clinician)).contentType(JSON).content(ack))
                .andExpect(status().isNoContent());
        mvc.perform(patch(path).with(as(admin)).contentType(JSON).content(ack))
                .andExpect(status().isConflict());
        mvc.perform(patch(path).with(as(admin)).contentType(JSON).content(resolve))
                .andExpect(status().isNoContent());
        assertThat(localCase.getAcknowledgedBy()).isEqualTo(clinician.getId());
        assertThat(localCase.getResolvedBy()).isEqualTo(admin.getId());
        assertThat(localCase.getResolvedAt()).isAfterOrEqualTo(localCase.getAcknowledgedAt());
        mvc.perform(get(API + "dashboard/summary").with(as(clinician)))
                .andExpect(jsonPath("$.active_emergencies").value(0))
                .andExpect(jsonPath("$.total_sessions").value(1));
        mvc.perform(post(REVIEWS + "search").with(as(clinician)).contentType(JSON)
                        .content("{\"state\":\"resolved\",\"query\":\"\"}"))
                .andExpect(jsonPath("$.items[0].resolvedAt").isNotEmpty());
    }

    @Test
    void hourlyTrendExcludesOlderAndOutOfScopeSessions() throws Exception {
        sample(local, "OLD", 40).setStartedAt(Instant.now().minus(25, ChronoUnit.HOURS));
        sample(local, "NEW", 40);
        sample(remote, "REMOTE", 40);
        String result = mvc.perform(get(API + "analytics/volume-trend").with(as(clinician)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(24))
                .andReturn().getResponse().getContentAsString();
        var rows = mapper.readTree(result);
        assertThat(rows.findValues("patients").stream().mapToInt(node -> node.asInt()).sum()).isOne();
        assertThat(Instant.parse(rows.get(0).path("bucket_start").asText()).plus(23, ChronoUnit.HOURS))
                .isEqualTo(Instant.parse(rows.get(23).path("bucket_start").asText()));
    }

    @Test
    void adminMustChooseAFacilityAndSymptomDuplicatesCollapse() throws Exception {
        mvc.perform(post(API + "ai/analyze").with(as(admin)).contentType(JSON)
                        .content("{\"patientId\":\"SYN-101\",\"symptoms\":[\"cough\"]}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message").isNotEmpty());
        var body = mapper.writeValueAsString(Map.of("hospitalId", remote, "patientId", "SYN-101",
                "symptoms", new String[] {"cough", " Cough ", "fever"}));
        mvc.perform(post(API + "ai/analyze").with(as(clinician)).contentType(JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post(API + "ai/analyze").with(as(admin)).contentType(JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.current_state.symptoms.length()").value(2));
    }

    @Test
    void occupancyRejectsStaleReadingsAndOverbooking() throws Exception {
        String path = API + "admin/hospitals/" + local + "/occupancy";
        String edit = "{\"previousBeds\":0,\"previousEr\":0,\"currentOccupancy\":40,\"erOccupancy\":6}";
        mvc.perform(patch(path).with(as(coordinator)).contentType(JSON).content(edit))
                .andExpect(status().isForbidden());
        mvc.perform(patch(path).with(as(admin)).contentType(JSON).content(edit.replace("40", "51")))
                .andExpect(status().isBadRequest());
        mvc.perform(patch(path).with(as(admin)).contentType(JSON).content(edit))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentOccupancy").value(40));
        mvc.perform(patch(path).with(as(admin)).contentType(JSON).content(edit))
                .andExpect(status().isConflict());
        mvc.perform(patch(API + "admin/users/" + admin.getId() + "/disable").with(as(admin)))
                .andExpect(status().isConflict());
    }

    @Test
    void appointmentChangesAreScopedAndCannotSkipConfirmation() throws Exception {
        String path = VISITS + "/" + visit(local).getId();
        String other = VISITS + "/" + visit(remote).getId();
        String confirm = "{\"previous\":\"pending\",\"status\":\"confirmed\"}";
        mvc.perform(get(VISITS).with(as(coordinator))).andExpect(jsonPath("$.total").value(1));
        mvc.perform(patch(other).with(as(coordinator)).contentType(JSON).content(confirm))
                .andExpect(status().isNotFound());
        mvc.perform(patch(path).with(as(coordinator)).contentType(JSON).content(confirm.replace("confirmed", "completed")))
                .andExpect(status().isConflict());
        mvc.perform(patch(path).with(as(coordinator)).contentType(JSON).content(confirm))
                .andExpect(status().isNoContent());
        mvc.perform(patch(path).with(as(coordinator)).contentType(JSON).content(confirm))
                .andExpect(status().isConflict());
        mvc.perform(patch(path).with(as(coordinator)).contentType(JSON)
                        .content("{\"previous\":\"confirmed\",\"status\":\"completed\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get(VISITS).with(as(coordinator))).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void prematureCompletionPreservesTheConfirmedVisitAndBothCalendarLocks() throws Exception {
        var doctor = addDoctor(local, "On duty");
        var visit = visit(local);
        var start = Instant.now().plusSeconds(172800).truncatedTo(ChronoUnit.SECONDS);
        visit.setScheduledAt(start);
        visit.setStatus("confirmed");
        visit.setDoctorId(doctor);
        visits.saveAndFlush(visit);
        mvc.perform(patch(VISITS + "/" + visit.getId()).with(as(coordinator)).contentType(JSON)
                        .content("{\"previous\":\"confirmed\",\"status\":\"completed\"}"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message").value(
                        "This visit cannot be completed before its scheduled start."));
        mvc.perform(get(VISITS).with(as(coordinator))).andExpect(jsonPath("$.items[0].status").value("confirmed"))
                .andExpect(jsonPath("$.serverTime").exists());
        assertThat(visits.overlapping(local, doctor, "OTHER", start.minusSeconds(1800), start.plusSeconds(1800))).hasSize(1);
        assertThat(visits.overlapping(local, "OTHER", "EXAMPLE", start.minusSeconds(1800), start.plusSeconds(1800))).hasSize(1);
    }

    @Test
    void historyIncludesOnlyMatchingClosedVisitsAtThisSite() throws Exception {
        var closed = visit(local);
        closed.setStatus("completed");
        visit(remote).setStatus("cancelled");
        visit(local);
        visits.flush();
        mvc.perform(post(VISITS + "/history/search").with(as(coordinator)).contentType(JSON)
                .content("{\"reference\":\"EXAMPLE\"}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(1)).andExpect(jsonPath("$.items[0].id").value(closed.getId()));
        mvc.perform(post(VISITS + "/history/search").with(as(coordinator)).contentType(JSON)
                .content("{\"reference\":\"OTHER\"}")).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void clinicAdminOnlySeesAndChangesStaffAtHome() throws Exception {
        var manager = staff(UserRole.CLINIC_ADMIN);
        var other = staff(UserRole.RECEPTIONIST);
        other.setHospitalId(remote);
        accounts.flush();
        mvc.perform(get(API + "admin/hospitals").with(as(manager)))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].id").value(local));
        mvc.perform(get(API + "admin/users").with(as(manager)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[?(@.hospitalId == '" + remote + "')]").isEmpty());
        mvc.perform(patch(API + "admin/users/" + other.getId() + "/disable").with(as(manager)))
                .andExpect(status().isNotFound());
        mvc.perform(patch(API + "admin/users/" + clinician.getId() + "/role").with(as(manager)).contentType(JSON)
                .content("{\"role\":\"ADMIN\"}")).andExpect(status().isForbidden());
        mvc.perform(post(API + "admin/users").with(as(manager)).contentType(JSON).content(
                mapper.writeValueAsString(Map.of("email","other@example.test","fullName","Example User",
                        "role","COORDINATOR","hospitalId",remote)))).andExpect(status().isForbidden());
        mvc.perform(get(API + "admin/audit/verify").with(as(manager))).andExpect(status().isForbidden());
        mvc.perform(patch(API + "admin/users/" + clinician.getId() + "/role").with(as(manager)).contentType(JSON)
                .content("{\"role\":\"COORDINATOR\"}")).andExpect(status().isOk());
        assertThat(clinician.getSessionVersion()).isEqualTo(1);
        assertThat(other.isEnabled()).isTrue();
    }

    @Test
    void receptionCanConfirmButCannotCompleteOrReadClinicalOrRemoteRecords() throws Exception {
        var desk = staff(UserRole.RECEPTIONIST);
        var appointment = visit(local);
        var outside = visit(remote);
        outside.setPatientCode("SECRET-OTHER-CLINIC");
        visits.flush();
        String confirm = "{\"previous\":\"pending\",\"status\":\"confirmed\"}";
        mvc.perform(get(VISITS).with(as(desk))).andExpect(jsonPath("$.total").value(1));
        mvc.perform(patch(VISITS + "/" + outside.getId()).with(as(desk)).contentType(JSON).content(confirm))
                .andExpect(status().isNotFound()).andExpect(result -> assertThat(result.getResponse().getContentAsString())
                        .doesNotContain(outside.getPatientCode()));
        mvc.perform(patch(VISITS + "/" + appointment.getId()).with(as(desk)).contentType(JSON).content(confirm))
                .andExpect(status().isNoContent());
        mvc.perform(patch(VISITS + "/" + appointment.getId()).with(as(desk)).contentType(JSON)
                .content("{\"previous\":\"confirmed\",\"status\":\"completed\"}")).andExpect(status().isForbidden());
        for (String path : java.util.List.of("admin/audit","admin/users","coordination/queue","triage/sessions",
                "analytics/volume-trend","emergency/high-risk","dashboard/summary")) {
            mvc.perform(get(API + path).with(as(desk))).andExpect(status().isForbidden());
        }
    }

    private String addDoctor(String facility, String name) throws Exception {
        String payload = mapper.writeValueAsString(Map.of("fullName", name, "specialty", "Example",
                "department", "Demo", "hospitalId", facility));
        String response = mvc.perform(post(API + "admin/doctors").with(as(admin)).contentType(JSON).content(payload))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).path("id").asText();
    }

    private String booking(String doctor, Instant start, String patient) throws Exception {
        return mapper.writeValueAsString(Map.of("patientCode", patient, "doctorId", doctor,
                "scheduledAt", start, "appointmentType", "phone"));
    }

    @Test
    void bookingChecksHospitalAndBothCalendarsIncludingAdjacentSlots() throws Exception {
        String first = addDoctor(local, "First Doctor");
        String second = addDoctor(local, "Second Doctor");
        String outside = addDoctor(remote, "Remote Doctor");
        for (String code : java.util.List.of("DEMO-A", "DEMO-B")) {
            mvc.perform(post(API + "ai/analyze").with(as(clinician)).contentType(JSON)
                    .content(mapper.writeValueAsString(Map.of("patientId", code, "symptoms", new String[]{"test"}))))
                    .andExpect(status().isOk());
        }
        Instant start = Instant.now().plus(1, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MINUTES);
        mvc.perform(post(VISITS).with(as(coordinator)).contentType(JSON).content(booking(outside, start, "DEMO-A")))
                .andExpect(status().isNotFound());
        mvc.perform(post(VISITS).with(as(coordinator)).contentType(JSON).content(booking(first, start, "DEMO-A")))
                .andExpect(status().isCreated());
        mvc.perform(post(VISITS).with(as(coordinator)).contentType(JSON).content(booking(first, start.plusSeconds(60), "DEMO-B")))
                .andExpect(status().isConflict());
        mvc.perform(post(VISITS).with(as(coordinator)).contentType(JSON).content(booking(second, start.minusSeconds(60), "DEMO-A")))
                .andExpect(status().isConflict());
        mvc.perform(post(VISITS).with(as(coordinator)).contentType(JSON).content(booking(first, start.plusSeconds(1800), "DEMO-B")))
                .andExpect(status().isCreated());
        mvc.perform(post(VISITS).with(as(coordinator)).contentType(JSON).content(booking(first, Instant.EPOCH, "DEMO-B")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void coordinatorCannotRegisterDoctors() throws Exception {
        mvc.perform(post(API + "admin/doctors").with(as(coordinator)).contentType(JSON).content("{}"))
                .andExpect(status().isForbidden());
    }
}
