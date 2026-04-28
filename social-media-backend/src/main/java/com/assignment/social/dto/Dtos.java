package com.assignment.social.dto;

import com.assignment.social.entity.Comment;
import com.assignment.social.entity.Post;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

// ===== REQUEST DTOs =====

public class Dtos {

    @Data
    public static class CreateUserRequest {
        @NotBlank(message = "Username is required")
        private String username;
        private Boolean isPremium = false;
    }

    @Data
    public static class CreateBotRequest {
        @NotBlank(message = "Bot name is required")
        private String name;
        private String personaDescription;
    }

    @Data
    public static class CreatePostRequest {
        @NotNull(message = "Author ID is required")
        private Long authorId;

        @NotNull(message = "Author type is required (USER or BOT)")
        private Post.AuthorType authorType;

        @NotBlank(message = "Content is required")
        private String content;
    }

    @Data
    public static class CreateCommentRequest {
        @NotNull(message = "Author ID is required")
        private Long authorId;

        @NotNull(message = "Author type is required (USER or BOT)")
        private Comment.AuthorType authorType;

        @NotBlank(message = "Content is required")
        private String content;

        // Optional: for nested comments. 0 = top-level comment
        private Long parentCommentId;
        private Integer parentDepthLevel = 0;
    }

    @Data
    public static class LikePostRequest {
        @NotNull(message = "User ID is required")
        private Long userId;
    }

    // ===== RESPONSE DTOs =====

    @Data
    public static class PostResponse {
        private Long id;
        private Long authorId;
        private String authorType;
        private String content;
        private LocalDateTime createdAt;
        private Long viralityScore;
        private Long likeCount;
    }

    @Data
    public static class CommentResponse {
        private Long id;
        private Long postId;
        private Long authorId;
        private String authorType;
        private String content;
        private Integer depthLevel;
        private Long parentCommentId;
        private LocalDateTime createdAt;
    }

    @Data
    public static class ViralityResponse {
        private Long postId;
        private Long viralityScore;
        private String lastAction;
    }
}
