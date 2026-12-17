package com.aegiscare.repository;

import com.aegiscare.entity.TriageSession;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.time.Instant;

public interface TriageSessionRepository extends JpaRepository<TriageSession, String> {
    String SCOPE = " from TriageSession s where (:scope is null or s.hospitalId = :scope) ";
    // Keep the existing emergency center threshold separate from the scoring service's escalation flag.
    String OPEN = SCOPE + "and (s.riskScore >= 70 or s.escalationNeeded = true) and s.status <> 'resolved' ";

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
}
