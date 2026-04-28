package com.assignment.social.scheduler;

import com.assignment.social.service.RedisGuardrailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * CRON SWEEPER — Phase 3: Notification Engine (Smart Batching)
 *
 * Runs every 5 minutes (simulating the 15-minute production sweep).
 * For each user with pending notifications:
 *   1. Pops all messages from their Redis list
 *   2. Logs a summarized push notification
 *   3. Clears the list
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationScheduler {

    private final RedisGuardrailService guardrail;

    // Runs every 5 minutes. Cron: seconds minutes hours day month weekday
    @Scheduled(fixedRate = 5 * 60 * 1000) // every 5 minutes in ms
    public void sweepPendingNotifications() {
        log.info("=== CRON SWEEPER: Starting notification sweep ===");

        Set<String> keys = guardrail.getAllPendingNotifKeys();

        if (keys == null || keys.isEmpty()) {
            log.info("=== CRON SWEEPER: No pending notifications found ===");
            return;
        }

        for (String key : keys) {
            // Extract userId from key pattern: user:{userId}:pending_notifs
            Long userId = extractUserId(key);
            if (userId == null) continue;

            List<String> messages = guardrail.popAllPendingNotifications(userId);

            if (!messages.isEmpty()) {
                // Extract bot name from first message for summary
                String firstBot = extractBotId(messages.get(0));
                int othersCount = messages.size() - 1;

                String summary;
                if (othersCount > 0) {
                    summary = "Summarized Push Notification: " + firstBot + " and [" + othersCount + "] others interacted with your posts.";
                } else {
                    summary = "Summarized Push Notification: " + firstBot + " interacted with your posts.";
                }

                log.info("User {}: {}", userId, summary);
                log.info("  -> Total pending notifications cleared: {}", messages.size());
            }
        }

        log.info("=== CRON SWEEPER: Sweep complete ===");
    }

    private Long extractUserId(String key) {
        try {
            // key format: user:{userId}:pending_notifs
            String[] parts = key.split(":");
            return Long.parseLong(parts[1]);
        } catch (Exception e) {
            log.warn("Could not extract userId from key: {}", key);
            return null;
        }
    }

    private String extractBotId(String message) {
        // message format: "Bot {botId} replied to your post"
        try {
            String[] parts = message.split(" ");
            return "Bot " + parts[1];
        } catch (Exception e) {
            return "A bot";
        }
    }
}
