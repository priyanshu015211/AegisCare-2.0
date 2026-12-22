package com.aegiscare.security;

import com.aegiscare.entity.UserAccount;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.util.List;
import java.util.Objects;

@Service
public class AuditTrail {
    private final JdbcTemplate db;
    private final Clock clock;
    private final AccessKeys keys;

    public AuditTrail(JdbcTemplate db, Clock clock, AccessKeys keys) {
        this.db = db;
        this.clock = clock;
        this.keys = keys;
    }

    public record Event(long number, long at, String actor, String site, String action, String reference, String outcome) {}
    public record Check(boolean valid, long count, String head) {}

    private String mac(String previous, Event event) {
        StringBuilder data = new StringBuilder("audit/v1/");
        for (Object field : List.of(previous, event.number(), event.at(), event.actor(), event.site(),
                event.action(), event.reference(), event.outcome())) {
            String text = field.toString();
            data.append(text.length()).append('#').append(text);
        }
        return keys.sign(data.toString());
    }

    @Transactional
    public void change(UserAccount actor, String site, String action, String ref) {
        add(actor.getId(), site, action, ref, "APPLIED");
    }

    @Transactional
    public void add(String actor, String site, String action, String reference, String outcome) {
        var cursor = head(true);
        var event = new Event(cursor.count() + 1, clock.millis(), Objects.toString(actor, "-"),
                Objects.toString(site, "-"), action, Objects.toString(reference, "-"), outcome);
        String signature = mac(cursor.head(), event);
        db.update("""
                insert into audit_events(sequence_no,occurred_ms,actor_id,site_id,event_type,object_id,outcome,event_mac)
                values(?,?,?,?,?,?,?,?)
                """, event.number(), event.at(), event.actor(), event.site(), action, event.reference(), outcome, signature);
        db.update("update audit_cursor set sequence_no=?, head_mac=? where singleton=1", event.number(), signature);
    }

    private Check head(boolean lock) {
        return db.queryForObject("select sequence_no,head_mac from audit_cursor where singleton=1" +
                (lock ? " for update" : ""), (rs, n) -> new Check(true, rs.getLong(1), rs.getString(2)));
    }

    private Event read(ResultSet rs, int row) throws SQLException {
        return new Event(rs.getLong("sequence_no"), rs.getLong("occurred_ms"), rs.getString("actor_id"),
                rs.getString("site_id"), rs.getString("event_type"), rs.getString("object_id"), rs.getString("outcome"));
    }

    public List<Event> recent(String scope, long before) {
        return db.query("select * from audit_events where (? is null or site_id=?) and sequence_no < ? " +
                "order by sequence_no desc limit 50", this::read, scope, scope, before);
    }

    @Transactional(isolation = org.springframework.transaction.annotation.Isolation.REPEATABLE_READ, readOnly = true)
    public Check verify() {
        var expected = head(false);
        return db.query("select * from audit_events order by sequence_no", rs -> {
            long count = 0;
            String previous = "ROOT";
            while (rs.next()) {
                var event = read(rs, 0);
                previous = mac(previous, event);
                if (++count != event.number() || !previous.equals(rs.getString("event_mac"))) {
                    return new Check(false, count, "");
                }
            }
            return new Check(count == expected.count() && previous.equals(expected.head()), count, previous);
        });
    }
}
