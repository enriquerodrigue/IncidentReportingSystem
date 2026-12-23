package com.incidents.incident.activity;

import com.incidents.incident.Incident;
import com.incidents.user.User;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/** Writes timeline entries. Called inside the same transaction as the change it describes. */
@Component
public class ActivityRecorder {

    private final IncidentEventRepository eventRepository;
    private final Clock clock;

    public ActivityRecorder(IncidentEventRepository eventRepository, Clock clock) {
        this.eventRepository = eventRepository;
        this.clock = clock;
    }

    public void record(Incident incident, User actor, EventType type) {
        record(incident, actor, type, null);
    }

    public void record(Incident incident, User actor, EventType type, String detail) {
        eventRepository.save(new IncidentEvent(incident, actor, type, detail, LocalDateTime.now(clock)));
    }
}
