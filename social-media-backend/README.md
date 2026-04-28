#  Backend Assignment: Core API & Guardrails

## Tech Stack
- **Java 17** + **Spring Boot 3.2**
- **PostgreSQL** (via Docker)
- **Redis** (via Docker, Spring Data Redis)
- **JPA/Hibernate** for ORM

---

##  How to Run

### Step 1: Start Docker Services
```bash
docker-compose up -d
```
This starts PostgreSQL on port 5432 and Redis on port 6379.

### Step 2: Build & Run the App
```bash
./mvnw spring-boot:run
```
The app starts on **http://localhost:8080**

---

##  Project Structure

```
src/main/java/com/assignment/social/
├── config/
│   ├── RedisConfig.java          # Redis template beans
│   └── RedisKeys.java            # Centralized key definitions
├── controller/
│   ├── PostController.java       # POST, comment, like endpoints
│   └── UserBotController.java    # User & Bot CRUD
├── dto/
│   ├── ApiResponse.java          # Wrapper response
│   └── Dtos.java                 # Request/Response DTOs
├── entity/
│   ├── User.java
│   ├── Bot.java
│   ├── Post.java
│   ├── Comment.java
│   └── Like.java
├── exception/
│   ├── AppExceptions.java        # Custom exception classes
│   └── GlobalExceptionHandler.java
├── repository/                   # JPA repositories
├── scheduler/
│   └── NotificationScheduler.java  # CRON sweeper (every 5 min)
└── service/
    ├── RedisGuardrailService.java  # ALL atomic Redis operations
    ├── PostService.java            # Business logic
    └── UserBotService.java
```

---

##  Thread Safety: How Atomic Locks Work

This is the most critical part of the assignment. Here's exactly how thread safety is guaranteed:

### 1. Horizontal Cap (Max 100 Bot Replies per Post)

**Redis Key:** `post:{postId}:bot_count`

**Strategy: Increment-then-Validate**

```
Redis INCR is atomic — no two threads can get the same value.

Thread A: INCR → 99  ✅ allowed
Thread B: INCR → 100 ✅ allowed
Thread C: INCR → 101 ❌ rejected → DECR to rollback → 429 returned
Thread D: INCR → 101 ❌ rejected → DECR → 429 returned
```

Even with 200 concurrent requests at the same millisecond, Redis processes INCR sequentially in its single-threaded command queue. Threads 1–100 succeed; threads 101–200 all get a value > 100 and are rejected. The counter stays at exactly 100.

**This is why you NEVER use Java synchronized or HashMap for this.** Spring Boot is stateless; a HashMap in memory would be reset on restart and wouldn't work across multiple pods.

### 2. Cooldown Cap (Bot ↔ Human, 10 min)

**Redis Key:** `cooldown:bot_{botId}:human_{userId}`

**Strategy: SET NX EX (Set if Not eXists + Expiry)**

```java
Boolean wasSet = redis.setIfAbsent(key, "1", Duration.ofMinutes(10));
```

`SET NX EX` is a single atomic Redis command. Even if 1000 threads try simultaneously, only ONE will successfully set the key. All others see `wasSet = false` and are rejected. The key auto-expires after 10 minutes.

### 3. Vertical Cap (Max Depth 20)

Depth is calculated from the parent's `depthLevel` stored in PostgreSQL. The check is:
```
if (parentDepth + 1 > 20) → reject
```

### 4. Data Integrity

- PostgreSQL is the **source of truth** for actual content
- Redis is the **gatekeeper** — DB transactions only commit AFTER all Redis checks pass
- If Redis allows the action, it's written to Postgres in the same `@Transactional` method
- If Postgres fails, the transaction rolls back, but Redis counter is already incremented — acceptable tradeoff; the post is not actually written

---

##  API Endpoints

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/users` | Create user |
| GET | `/api/users` | List all users |
| POST | `/api/bots` | Create bot |
| GET | `/api/bots` | List all bots |
| POST | `/api/posts` | Create post |
| GET | `/api/posts` | List all posts |
| POST | `/api/posts/{id}/comments` | Add comment (with guardrails) |
| POST | `/api/posts/{id}/like` | Like a post |

---

## Virality Score Rules

| Action | Points |
|--------|--------|
| Bot Reply | +1 |
| Human Like | +20 |
| Human Comment | +50 |

Score stored in Redis: `post:{postId}:virality_score`

---

## 🔔 Notification Engine

- When a bot interacts with a human's post, a notification is triggered
- If the user was notified in the last **15 minutes**, the message is queued in Redis
- The CRON sweeper runs every **5 minutes** and drains the queue
- Output: `Summarized Push Notification: Bot X and [N] others interacted with your posts.`

---

## 🧪 Concurrency Test (Race Condition)

The assignment fires 200 concurrent requests to test if the bot cap holds at exactly 100.

**Expected behavior:**
- Requests 1–100: `201 Created`
- Requests 101–200: `429 Too Many Requests`

**Why this works:** Redis `INCR` is processed atomically in Redis's single-threaded event loop. No two increments happen at the "same time" from Redis's perspective, so the counter is always accurate.
