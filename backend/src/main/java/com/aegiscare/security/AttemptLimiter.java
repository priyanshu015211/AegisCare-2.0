package com.aegiscare.security;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import java.time.Clock;
import java.util.Locale;

/** Shared counters survive restarts. Commit before credential checks, including failed transactions. */
@Service
public class AttemptLimiter {
    private final JdbcTemplate db;
    private final AccessKeys keys;
    private final Clock clock;
    public AttemptLimiter(JdbcTemplate db, AccessKeys keys, Clock clock) {
        this.db = db;
        this.keys = keys;
        this.clock = clock;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void check(String flow, String identifier, String address, int ceiling) {
        long now = clock.millis();
        db.queryForObject("select marker from access_guards where guard_name='rate' for update", Integer.class);
        db.update("delete from attempt_counters where expires_ms<=?", now);
        boolean allowed = count(keys.sign("ip/" + address), now, 180)
                && count(keys.sign(flow + "/" + identifier.trim().toLowerCase(Locale.ROOT)), now, ceiling);
        if (!allowed) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                "Too many requests. Try again in 15 minutes.");
    }

    private boolean count(String bucket, long now, int max) {
        int changed = db.update("update attempt_counters set attempts=attempts+1 where bucket=?", bucket);
        if (changed == 0) {
            db.update("insert into attempt_counters(bucket, attempts, expires_ms) values(?,1,?)",
                    bucket, now + 900_000);
            return true;
        }
        return db.queryForObject("select attempts from attempt_counters where bucket=?", Integer.class, bucket) <= max;
    }
}
