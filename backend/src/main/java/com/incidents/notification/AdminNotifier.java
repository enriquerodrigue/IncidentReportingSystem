package com.incidents.notification;

import com.incidents.incident.AdminNotificationEvent;
import com.incidents.incident.AdminNotificationEvent.Recipient;
import com.incidents.mail.EmailService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Emails every active admin when a report is ready for them:
 *  - a supervisor reviewed one of their officer's reports, or
 *  - a supervisor submitted a report of their own.
 * Same approach as SupervisorNotifier: after the change is saved, in the background, failures logged.
 * Each admin gets their own email, so one bad address doesn't stop the others.
 */
@Component
public class AdminNotifier {

    private static final Logger log = LoggerFactory.getLogger(AdminNotifier.class);

    private final EmailService emailService;
    private final String frontendUrl;

    public AdminNotifier(EmailService emailService, @Value("${app.frontend-url}") String frontendUrl) {
        this.emailService = emailService;
        this.frontendUrl = frontendUrl;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAdminNotification(AdminNotificationEvent event) {
        String subject = subject(event);
        for (Recipient admin : event.recipients()) {
            try {
                emailService.send(admin.email(), subject, body(event, admin));
            } catch (RuntimeException e) {
                log.error("Could not email admin {} about report {}", admin.email(), event.reference(), e);
            }
        }
    }

    String subject(AdminNotificationEvent event) {
        return switch (event.reason()) {
            case SUPERVISOR_REVIEWED -> "%s reviewed by %s, ready for admin review: %s"
                    .formatted(event.reference(), event.supervisorName(), event.title());
            case SUBMITTED_BY_SUPERVISOR -> "New report %s from supervisor %s: %s"
                    .formatted(event.reference(), event.supervisorName(), event.title());
        };
    }

    String body(AdminNotificationEvent event, Recipient admin) {
        String intro = switch (event.reason()) {
            case SUPERVISOR_REVIEWED -> "%s has reviewed a report from %s. It's ready for your final review."
                    .formatted(event.supervisorName(), event.authorName());
            case SUBMITTED_BY_SUPERVISOR -> "%s (supervisor) has submitted a new incident report. "
                    .formatted(event.supervisorName())
                    + "Reports from supervisors come straight to admins for review.";
        };
        return """
                Hi %s,

                %s

                %s
                Sign in to read the full report and mark it as reviewed:
                %s

                You're receiving this because you're an admin of the Incident Reporting System.
                """.formatted(admin.name(), intro,
                ReportEmailFormat.summary(event.reference(), event.title(), event.type(), event.location(),
                        event.severity(), event.occurredAt()),
                ReportEmailFormat.link(frontendUrl, event.incidentId()));
    }
}
