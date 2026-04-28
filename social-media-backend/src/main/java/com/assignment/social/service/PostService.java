package com.assignment.social.service;

import com.assignment.social.dto.Dtos;
import com.assignment.social.entity.Comment;
import com.assignment.social.entity.Like;
import com.assignment.social.entity.Post;
import com.assignment.social.exception.AppExceptions;
import com.assignment.social.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class PostService {

    private final PostRepository postRepository;
    private final UserRepository userRepository;
    private final BotRepository botRepository;
    private final CommentRepository commentRepository;
    private final LikeRepository likeRepository;
    private final RedisGuardrailService guardrail;

    // =========================================================================
    // CREATE POST
    // =========================================================================

    @Transactional
    public Dtos.PostResponse createPost(Dtos.CreatePostRequest req) {
        // Validate author exists
        validateAuthor(req.getAuthorId(), req.getAuthorType().name());

        Post post = Post.builder()
                .authorId(req.getAuthorId())
                .authorType(req.getAuthorType())
                .content(req.getContent())
                .build();

        Post saved = postRepository.save(post);
        log.info("Post created: id={}", saved.getId());
        return toPostResponse(saved);
    }

    // =========================================================================
    // GET ALL POSTS
    // =========================================================================

    public List<Dtos.PostResponse> getAllPosts() {
        return postRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(this::toPostResponse)
                .collect(Collectors.toList());
    }

    public Dtos.PostResponse getPost(Long postId) {
        Post post = findPost(postId);
        return toPostResponse(post);
    }

    // =========================================================================
    // ADD COMMENT — with all guardrails
    // =========================================================================

    /**
     * Adds a comment to a post.
     *
     * Guardrail order (as per assignment):
     * 1. Cooldown check (bot-human) — checked first so we fail fast
     * 2. Horizontal cap (max 100 bot replies per post)
     * 3. Vertical cap (max depth 20)
     * 4. DB write (only if Redis allows)
     * 5. Virality score update
     * 6. Notification push
     *
     * DB transaction only commits if ALL Redis guardrails pass.
     */
    @Transactional
    public Dtos.CommentResponse addComment(Long postId, Dtos.CreateCommentRequest req) {
        Post post = findPost(postId);
        validateAuthor(req.getAuthorId(), req.getAuthorType().name());

        // Calculate depth
        int depth = req.getParentDepthLevel() != null ? req.getParentDepthLevel() + 1 : 0;

        boolean isBot = req.getAuthorType() == Comment.AuthorType.BOT;

        if (isBot) {
            // ---- GUARDRAIL: Cooldown (bot cannot interact with post owner if they are a human) ----
            // We apply cooldown between bot and post owner (if post owner is a user)
            if (post.getAuthorType() == Post.AuthorType.USER) {
                guardrail.checkAndSetCooldown(req.getAuthorId(), post.getAuthorId());
            }

            // ---- GUARDRAIL: Horizontal Cap (max 100 bot replies) ----
            guardrail.checkAndIncrementBotCount(postId);

            // ---- GUARDRAIL: Vertical Cap (max depth 20) ----
            guardrail.checkVerticalCap(depth);
        } else {
            // Human comment — still check vertical cap
            guardrail.checkVerticalCap(depth);
        }

        // All guardrails passed — write to DB
        Comment comment = Comment.builder()
                .postId(postId)
                .authorId(req.getAuthorId())
                .authorType(req.getAuthorType())
                .content(req.getContent())
                .depthLevel(depth)
                .parentCommentId(req.getParentCommentId())
                .build();

        Comment saved = commentRepository.save(comment);

        // Update virality score
        long points = isBot ? 1 : 50; // Bot reply = +1, Human comment = +50
        guardrail.incrementViralityScore(postId, points);

        // Notification logic (only for bot interactions with human post owners)
        if (isBot && post.getAuthorType() == Post.AuthorType.USER) {
            handleNotification(post.getAuthorId(), req.getAuthorId());
        }

        log.info("Comment added: postId={}, commentId={}, depth={}", postId, saved.getId(), depth);
        return toCommentResponse(saved);
    }

    // =========================================================================
    // LIKE POST — Human Like = +20 points
    // =========================================================================

    @Transactional
    public Dtos.PostResponse likePost(Long postId, Dtos.LikePostRequest req) {
        Post post = findPost(postId);

        // Validate user exists
        userRepository.findById(req.getUserId())
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException(
                        "User not found: " + req.getUserId()));

        // Prevent duplicate likes
        if (likeRepository.existsByPostIdAndUserId(postId, req.getUserId())) {
            throw new AppExceptions.BadRequestException("User already liked this post.");
        }

        Like like = Like.builder()
                .postId(postId)
                .userId(req.getUserId())
                .build();
        likeRepository.save(like);

        // Human Like = +20 virality points
        guardrail.incrementViralityScore(postId, 20);

        log.info("Post {} liked by user {}", postId, req.getUserId());
        return toPostResponse(post);
    }

    // =========================================================================
    // HELPERS
    // =========================================================================

    private void handleNotification(Long userId, Long botId) {
        String message = "Bot " + botId + " replied to your post";
        boolean canSendNow = guardrail.checkAndSetNotifThrottle(userId);

        if (canSendNow) {
            log.info("Push Notification Sent to User {}: {}", userId, message);
        } else {
            guardrail.pushPendingNotification(userId, message);
            log.debug("Notification throttled for user {}, added to pending list", userId);
        }
    }

    private Post findPost(Long postId) {
        return postRepository.findById(postId)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException(
                        "Post not found: " + postId));
    }

    private void validateAuthor(Long authorId, String authorType) {
        if ("USER".equals(authorType)) {
            userRepository.findById(authorId)
                    .orElseThrow(() -> new AppExceptions.ResourceNotFoundException(
                            "User not found: " + authorId));
        } else if ("BOT".equals(authorType)) {
            botRepository.findById(authorId)
                    .orElseThrow(() -> new AppExceptions.ResourceNotFoundException(
                            "Bot not found: " + authorId));
        }
    }

    private Dtos.PostResponse toPostResponse(Post post) {
        Dtos.PostResponse res = new Dtos.PostResponse();
        res.setId(post.getId());
        res.setAuthorId(post.getAuthorId());
        res.setAuthorType(post.getAuthorType().name());
        res.setContent(post.getContent());
        res.setCreatedAt(post.getCreatedAt());
        res.setViralityScore(guardrail.getViralityScore(post.getId()));
        res.setLikeCount(likeRepository.countByPostId(post.getId()));
        return res;
    }

    private Dtos.CommentResponse toCommentResponse(Comment c) {
        Dtos.CommentResponse res = new Dtos.CommentResponse();
        res.setId(c.getId());
        res.setPostId(c.getPostId());
        res.setAuthorId(c.getAuthorId());
        res.setAuthorType(c.getAuthorType().name());
        res.setContent(c.getContent());
        res.setDepthLevel(c.getDepthLevel());
        res.setParentCommentId(c.getParentCommentId());
        res.setCreatedAt(c.getCreatedAt());
        return res;
    }
}
