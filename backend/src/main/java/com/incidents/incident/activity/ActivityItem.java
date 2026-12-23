package com.incidents.incident.activity;

import com.incidents.incident.dto.PersonRef;

import java.time.LocalDateTime;

/**
 * One line of a report's timeline: either an event (kind=EVENT, with type/detail) or a comment (kind=COMMENT, with body).
 * key is unique across both, e.g. "e-12" or "c-3".
 */
public record ActivityItem(
        String key,
        Kind kind,
        EventType type,
        String detail,
        String body,
        PersonRef actor,
        LocalDateTime createdAt
) {
    public enum Kind { EVENT, COMMENT }

    public static ActivityItem from(IncidentEvent e) {
        return new ActivityItem("e-" + e.getId(), Kind.EVENT, e.getType(), e.getDetail(), null,
                PersonRef.from(e.getActor()), e.getCreatedAt());
    }

    public static ActivityItem from(IncidentComment c) {
        return new ActivityItem("c-" + c.getId(), Kind.COMMENT, null, null, c.getBody(),
                PersonRef.from(c.getAuthor()), c.getCreatedAt());
    }
}
