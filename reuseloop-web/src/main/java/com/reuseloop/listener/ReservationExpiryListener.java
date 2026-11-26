package com.reuseloop.listener;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import com.reuseloop.service.ReservationService;

/**
 * Periodically expires active reservations. The claim path also performs lazy
 * expiration, so correctness does not depend on the exact scheduler interval.
 */
@WebListener
public class ReservationExpiryListener implements ServletContextListener {

    private static final long INITIAL_DELAY_SECONDS = 60;
    private static final long PERIOD_SECONDS = 300;

    private ScheduledExecutorService scheduler;

    @Override
    public void contextInitialized(ServletContextEvent event) {
        try {
            ReservationService service = ReservationService.createDefault();
            scheduler = Executors.newSingleThreadScheduledExecutor(
                    daemonThreadFactory());
            scheduler.scheduleWithFixedDelay(() -> {
                try {
                    int expired = service.expireDueReservations();
                    if (expired > 0) {
                        event.getServletContext().log(
                                "Expired " + expired + " reservation(s).");
                    }
                } catch (RuntimeException exception) {
                    event.getServletContext().log(
                            "Reservation expiry sweep failed.", exception);
                }
            }, INITIAL_DELAY_SECONDS, PERIOD_SECONDS, TimeUnit.SECONDS);
        } catch (RuntimeException exception) {
            // A missing database configuration must not prevent the web
            // application from starting; the claim endpoints will report it.
            event.getServletContext().log(
                    "Reservation expiry worker was not started.", exception);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    private static ThreadFactory daemonThreadFactory() {
        AtomicInteger counter = new AtomicInteger();
        return runnable -> {
            Thread thread = new Thread(runnable,
                    "reuseloop-expiry-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }
}
