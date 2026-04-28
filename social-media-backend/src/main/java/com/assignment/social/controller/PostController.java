package com.assignment.social.controller;

import com.assignment.social.dto.ApiResponse;
import com.assignment.social.dto.Dtos;
import com.assignment.social.service.PostService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/posts")
@RequiredArgsConstructor
public class PostController {

    private final PostService postService;

    // POST /api/posts — Create a new post
    @PostMapping
    public ResponseEntity<ApiResponse<Dtos.PostResponse>> createPost(
            @Valid @RequestBody Dtos.CreatePostRequest request) {
        Dtos.PostResponse response = postService.createPost(request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Post created successfully"));
    }

    // GET /api/posts — Get all posts
    @GetMapping
    public ResponseEntity<ApiResponse<List<Dtos.PostResponse>>> getAllPosts() {
        return ResponseEntity.ok(
                ApiResponse.success(postService.getAllPosts(), "Posts fetched successfully"));
    }

    // GET /api/posts/{postId} — Get a single post
    @GetMapping("/{postId}")
    public ResponseEntity<ApiResponse<Dtos.PostResponse>> getPost(@PathVariable Long postId) {
        return ResponseEntity.ok(
                ApiResponse.success(postService.getPost(postId), "Post fetched"));
    }

    // POST /api/posts/{postId}/comments — Add a comment to a post
    @PostMapping("/{postId}/comments")
    public ResponseEntity<ApiResponse<Dtos.CommentResponse>> addComment(
            @PathVariable Long postId,
            @Valid @RequestBody Dtos.CreateCommentRequest request) {
        Dtos.CommentResponse response = postService.addComment(postId, request);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(response, "Comment added successfully"));
    }

    // POST /api/posts/{postId}/like — Like a post
    @PostMapping("/{postId}/like")
    public ResponseEntity<ApiResponse<Dtos.PostResponse>> likePost(
            @PathVariable Long postId,
            @Valid @RequestBody Dtos.LikePostRequest request) {
        Dtos.PostResponse response = postService.likePost(postId, request);
        return ResponseEntity.ok(ApiResponse.success(response, "Post liked successfully"));
    }
}
