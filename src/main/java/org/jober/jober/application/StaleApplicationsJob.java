package org.jober.jober.application;

import org.jober.jober.common.enums.ApplicationStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

@Component
public class StaleApplicationsJob {

    private static final Logger log = LoggerFactory.getLogger(StaleApplicationsJob.class);

    private final ApplicationRepository applicationRepository;
    private final Clock clock;

    public StaleApplicationsJob(ApplicationRepository applicationRepository, Clock clock) {
        this.applicationRepository = applicationRepository;
        this.clock = clock;
    }

    @Scheduled(cron = "0 0 8 * * *")
    @Transactional(readOnly = true)
    public void reportStaleApplications() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(14);
        List<Application> staleApplications = applicationRepository
                .findByStatusAndUpdatedAtBefore(ApplicationStatus.APPLIED, cutoff);

        log.info("Found {} stale APPLIED applications (no update for 14+ days)", staleApplications.size());
        for (Application app : staleApplications) {
            log.info("Stale application id={}, studentId={}, jobOfferId={}, updatedAt={}",
                    app.getId(),
                    app.getStudent().getId(),
                    app.getJobOffer().getId(),
                    app.getUpdatedAt());
        }
    }
}