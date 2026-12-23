package com.incidents.notification;

import com.incidents.incident.IncidentSubmittedEvent;
import com.incidents.mail.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Emails an officer's supervisor when the officer submits a report.
 *
 *  - AFTER_COMMIT: only runs once the report is safely saved (no email for a submission that failed).
 *  - @Async: runs on a background thread, so a slow or unavailable mail server never delays
 *    or breaks the officer's submission. Failures are logged instead.
 *  - The email has a summary and a link, not the full description: report content stays in the app,
 *    where only supervisors and admins can read it.
 */
@Component
public class SupervisorNotifier {

    private static final Logger log = LoggerFactory.getLogger(SupervisorNotifier.class);

    private final EmailService emailService;
    private final String frontendUrl;

    public SupervisorNotifier(EmailService emailService, @Value("${app.frontend-url}") String frontendUrl) {
        this.emailService = emailService;
        this.frontendUrl = frontendUrl;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onIncidentSubmitted(IncidentSubmittedEvent event) {
        try {
            emailService.send(event.supervisorEmail(), subject(event), body(event));
        } catch (RuntimeException e) {
            log.error("Could not email supervisor about report {}", event.reference(), e);
        }
    }

    String subject(IncidentSubmittedEvent event) {
        return "New report %s from %s: %s".formatted(event.reference(), event.officerName(), event.title());
    }

    String body(IncidentSubmittedEvent event) {
        return """
                Hi %s,

                %s has submitted a new incident report that needs your review.

                %s
                Sign in to read the full report and mark it as reviewed:
                %s

                You're receiving this because %s is assigned to you as their supervisor.
                """.formatted(event.supervisorName(), event.officerName(),
                ReportEmailFormat.summary(event.reference(), event.title(), event.type(), event.location(),
                        event.severity(), event.occurredAt()),
                ReportEmailFormat.link(frontendUrl, event.incidentId()), event.officerName());
    }
}
