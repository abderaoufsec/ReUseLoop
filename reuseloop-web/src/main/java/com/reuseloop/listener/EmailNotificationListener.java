package com.reuseloop.listener;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import com.reuseloop.dao.JdbcEmailOutboxDao;
import com.reuseloop.service.BrevoEmailService;
import com.reuseloop.service.EmailOutboxWorker;
import com.reuseloop.util.Database;

/**
 * Starts the transactional email outbox worker when Brevo is configured.
 * Email delivery is optional: missing credentials never prevent the web
 * application from starting or using its in-app notification inbox.
 */
@WebListener
public final class EmailNotificationListener implements ServletContextListener {

    private static final long INITIAL_DELAY_SECONDS = 10;
    private static final long PERIOD_SECONDS = 30;

    private ScheduledExecutorService scheduler;

    @Override
    public void contextInitialized(ServletContextEvent event) {
        try {
            BrevoEmailService emailService = BrevoEmailService.fromEnvironment();
            if (!emailService.isConfigured()) {
                event.getServletContext().log(
                        "Brevo email notifications are disabled; configure the REUSELOOP_BREVO_* environment variables to enable them.");
                return;
            }

            EmailOutboxWorker worker = new EmailOutboxWorker(
                    new JdbcEmailOutboxDao(Database.getDataSource()),
                    emailService,
                    java.time.Clock.systemUTC());

            scheduler = Executors.newSingleThreadScheduledExecutor(
                    daemonThreadFactory());
            scheduler.scheduleWithFixedDelay(() -> {
                try {
                    worker.run();
                } catch (RuntimeException exception) {
                    event.getServletContext().log(
                            "Email notification worker failed; queued messages remain available for retry.",
                            exception);
                }
            }, INITIAL_DELAY_SECONDS, PERIOD_SECONDS, TimeUnit.SECONDS);

            event.getServletContext().log(
                    "Brevo transactional email notification worker started.");
        } catch (RuntimeException exception) {
            event.getServletContext().log(
                    "Brevo email notification worker was not started. In-app notifications remain available.",
                    exception);
            event.getServletContext().log(exception.getMessage(), Level.WARNING);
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
                    "reuseloop-email-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
    }
}
