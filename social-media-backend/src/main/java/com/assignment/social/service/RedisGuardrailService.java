package com.assignment.social.service;

import com.assignment.social.config.RedisKeys;
import com.assignment.social.exception.AppExceptions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Objects;

/**
 * GUARDRAIL SERVICE — All atomic Redis operations live here.
 *
 * Thread-safety strategy:
 *  - INCR is atomic in Redis: no two threads can get the same incremented value.
 *  - We use INCR then check: if the result > limit, we DECR and reject.
 *    This is the standard "increment-then-validate" pattern used in rate limiting.
 *  - Cooldown uses SET NX (SET if Not eXists) which is atomic — only one thread
 *    can successfully set the key; all others see it already exists.
 *  - EXISTS for vertical/depth check is safe because depth is computed from
 *    PostgreSQL data which is also constrained.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RedisGuardrailService {

    private static final int HORIZONTAL_CAP = 100;   // Max bot replies per post
    private static final int VERTICAL_CAP = 20;       // Max comment depth
    private static final Duration COOLDOWN_TTL = Duration.ofMinutes(10);  // Bot-human cooldown
    private static final Duration NOTIF_THROTTLE_TTL = Duration.ofMinutes(15); // Notification cooldown

    private final StringRedisTemplate redis;

    // =========================================================================
    // VIRALITY SCORE
    // =========================================================================

    /**
     * Increments virality score atomically.
     * @param postId    the post
     * @param points    points to add (1, 20, or 50)
     * @return new virality score
     */
    public Long incrementViralityScore(Long postId, long points) {
        String key = RedisKeys.viralityScore(postId);
        Long newScore = redis.opsForValue().increment(key, points);
        log.debug("Virality score for post {} updated to {}", postId, newScore);
        return newScore;
    }

    public Long getViralityScore(Long postId) {
        String val = redis.opsForValue().get(RedisKeys.viralityScore(postId));
        return val == null ? 0L : Long.parseLong(val);
    }

    // =========================================================================
    // HORIZONTAL CAP — Max 100 bot replies per post
    // =========================================================================

    /**
     * Atomically increments bot reply count and enforces the 100-reply cap.
     *
     * Thread-safe because:
     *   Redis INCR is a single atomic command. Even with 200 concurrent requests,
     *   each gets a unique incremented value. The first 100 succeed; 101st gets
     *   rejected and we DECR to keep the counter accurate.
     *
     * @throws AppExceptions.TooManyRequestsException if cap exceeded
     */
    public void checkAndIncrementBotCount(Long postId) {
        String key = RedisKeys.botCount(postId);
        Long count = redis.opsForValue().increment(key);

        if (count != null && count > HORIZONTAL_CAP) {
            // Rollback the increment so count stays accurate
            redis.opsForValue().decrement(key);
            log.warn("Horizontal cap exceeded for post {}. Current count: {}", postId, count - 1);
            throw new AppExceptions.TooManyRequestsException(
                "Post " + postId + " has reached the maximum of " + HORIZONTAL_CAP + " bot replies."
            );
        }
        log.debug("Bot count for post {} is now {}", postId, count);
    }

    public Long getBotCount(Long postId) {
        String val = redis.opsForValue().get(RedisKeys.botCount(postId));
        return val == null ? 0L : Long.parseLong(val);
    }

    // =========================================================================
    // VERTICAL CAP — Max depth 20
    // =========================================================================

    /**
     * Checks comment depth. Depth is stored in DB (not Redis) but validated here
     * to keep guardrail logic centralized.
     *
     * @param depth depth level of the new comment
     * @throws AppExceptions.TooManyRequestsException if depth > 20
     */
    public void checkVerticalCap(int depth) {
        if (depth > VERTICAL_CAP) {
            throw new AppExceptions.TooManyRequestsException(
                "Comment thread cannot go deeper than " + VERTICAL_CAP + " levels."
            );
        }
    }

    // =========================================================================
    // COOLDOWN CAP — Same bot cannot interact with same human within 10 min
    // =========================================================================

    /**
     * Checks and sets cooldown using Redis SET NX (atomic).
     *
     * Thread-safe because:
     *   setIfAbsent (SET NX EX) is a single atomic Redis command. Only one
     *   concurrent request will successfully set the key; all others will find
     *   it already present and be rejected.
     *
     * @param botId    the bot attempting the action
     * @param userId   the human user being interacted with
     * @throws AppExceptions.TooManyRequestsException if cooldown active
     */
    public void checkAndSetCooldown(Long botId, Long userId) {
        String key = RedisKeys.cooldown(botId, userId);
        // setIfAbsent = SET NX EX — atomic in Redis
        Boolean wasSet = redis.opsForValue().setIfAbsent(key, "1", COOLDOWN_TTL);

        if (Boolean.FALSE.equals(wasSet)) {
            Long ttl = redis.getExpire(key);
            log.warn("Cooldown active for bot {} and user {}. TTL: {}s", botId, userId, ttl);
            throw new AppExceptions.TooManyRequestsException(
                "Bot " + botId + " cannot interact with user " + userId +
                " for another " + (ttl != null ? ttl : "?") + " seconds."
            );
        }
        log.debug("Cooldown set for bot {} and user {}", botId, userId);
    }

    // =========================================================================
    // NOTIFICATION THROTTLE
    // =========================================================================

    /**
     * Checks if a user already received a notification in the last 15 minutes.
     * @return true if notification was sent (throttle key was set), false if already throttled
     */
    public boolean checkAndSetNotifThrottle(Long userId) {
        String key = RedisKeys.notifThrottle(userId);
        Boolean wasSet = redis.opsForValue().setIfAbsent(key, "1", NOTIF_THROTTLE_TTL);
        return Boolean.TRUE.equals(wasSet);
    }

    /**
     * Pushes a pending notification message into the user's Redis list.
     */
    public void pushPendingNotification(Long userId, String message) {
        String key = RedisKeys.pendingNotifs(userId);
        redis.opsForList().rightPush(key, message);
        log.debug("Pushed notification for user {}: {}", userId, message);
    }

    /**
     * Pops all pending notifications for a user (drains the list).
     */
    public java.util.List<String> popAllPendingNotifications(Long userId) {
        String key = RedisKeys.pendingNotifs(userId);
        Long size = redis.opsForList().size(key);
        if (size == null || size == 0) return java.util.List.of();

        java.util.List<String> messages = redis.opsForList().range(key, 0, -1);
        redis.delete(key);
        return messages == null ? java.util.List.of() : messages;
    }

    /**
     * Returns all user IDs that have pending notifications.
     */
    public java.util.Set<String> getAllPendingNotifKeys() {
        return redis.keys(RedisKeys.pendingNotifsPattern());
    }
}
