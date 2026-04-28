package com.assignment.social.config;

/**
 * Centralized Redis key definitions.
 * All keys follow the pattern: namespace:id:field
 */
public final class RedisKeys {

    private RedisKeys() {}

    // Virality score: post:{postId}:virality_score
    public static String viralityScore(Long postId) {
        return "post:" + postId + ":virality_score";
    }

    // Bot reply count (Horizontal Cap): post:{postId}:bot_count
    public static String botCount(Long postId) {
        return "post:" + postId + ":bot_count";
    }

    // Cooldown key: cooldown:bot_{botId}:human_{userId}
    public static String cooldown(Long botId, Long userId) {
        return "cooldown:bot_" + botId + ":human_" + userId;
    }

    // Notification throttle key: notif_throttle:user_{userId}
    public static String notifThrottle(Long userId) {
        return "notif_throttle:user_" + userId;
    }

    // Pending notifications list: user:{userId}:pending_notifs
    public static String pendingNotifs(Long userId) {
        return "user:" + userId + ":pending_notifs";
    }

    // Pattern to find all pending notification keys
    public static String pendingNotifsPattern() {
        return "user:*:pending_notifs";
    }
}
