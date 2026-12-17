package com.aegiscare.repository;

import com.aegiscare.entity.TriageSession;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.time.Instant;

public interface TriageSessionRepository extends JpaRepository<TriageSession, String> {
    String SCOPE = " from TriageSession s where (:scope is null or s.hospitalId = :scope) ";
    // Keep the existing emergency center threshold separate from the scoring service's escalation flag.
    String QUALIFIES = "and (s.riskScore >= 70 or s.escalationNeeded = true) ";
    String OPEN = SCOPE + QUALIFIES + "and s.status <> 'resolved' ";

    List<TriageSession> findTop25ByOrderByStartedAtDesc();
    List<TriageSession> findTop25ByHospitalIdOrderByStartedAtDesc(String hospitalId);

    interface SeverityTotal {
        String getLevel();
        long getTotal();
    }

    @Query("select s.severity as level, count(s) as total" + SCOPE + "group by s.severity")
    List<SeverityTotal> totals(@Param("scope") String scope);

    @Query("select count(s)" + OPEN)
    long countOpen(@Param("scope") String scope);

    @Query("select s" + OPEN + "order by s.riskScore desc, s.startedAt asc, s.id asc")
    List<TriageSession> openReviews(@Param("scope") String scope, Pageable page);

    @Query("select s.startedAt" + SCOPE + "and s.startedAt between :start and :end")
    List<Instant> startsInWindow(@Param("scope") String scope,
                                 @Param("start") Instant start, @Param("end") Instant end);

    interface ReviewRow {
        String getId();
        String getPatientCode();
        String getHospital();
        Integer getRiskScore();
        String getSeverity();
        String getStatus();
        Instant getStartedAt();
        Instant getAcknowledgedAt();
        Instant getResolvedAt();
    }

    String FILTER = "where (:scope is null or s.hospitalId = :scope) " + QUALIFIES + """
            and (:query = '' or locate(lower(:query), lower(s.patientCode)) > 0)
            and ((:state = 'open' and s.status <> 'resolved')
              or (:state = 'waiting' and s.status not in ('acknowledged','resolved'))
              or s.status = :state)
            """;

    @Query(value = """
            select s.id as id, s.patientCode as patientCode, h.name as hospital,
                   s.riskScore as riskScore, s.severity as severity, s.status as status,
                   s.startedAt as startedAt, s.acknowledgedAt as acknowledgedAt, s.resolvedAt as resolvedAt
            from TriageSession s left join Hospital h on h.id = s.hospitalId
            """ + FILTER + "order by s.riskScore desc, s.startedAt asc, s.id asc",
            countQuery = "select count(s) from TriageSession s " + FILTER)
    Page<ReviewRow> searchReviews(@Param("scope") String scope, @Param("state") String state,
                                  @Param("query") String query, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s" + SCOPE + QUALIFIES + "and s.id = :id")
    Optional<TriageSession> lockReview(@Param("scope") String scope, @Param("id") String id);
}
