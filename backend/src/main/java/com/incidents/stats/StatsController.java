package com.incidents.stats;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * GET /api/stats/dashboard?from=2026-11-19&to=2026-12-18   SUPERVISOR or ADMIN (default: last 30 days, max 1 year)
 * GET /api/stats/me                                          any signed-in user: counts for their home page
 */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    private final StatsService statsService;

    public StatsController(StatsService statsService) {
        this.statsService = statsService;
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('SUPERVISOR', 'ADMIN')")
    public DashboardStats dashboard(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return statsService.dashboard(from, to);
    }

    @GetMapping("/me")
    public MyStats me(@AuthenticationPrincipal UserDetails principal) {
        return statsService.mine(principal.getUsername());
    }
}
