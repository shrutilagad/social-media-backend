package com.assignment.social.controller;

import com.assignment.social.dto.ApiResponse;
import com.assignment.social.dto.Dtos;
import com.assignment.social.entity.Bot;
import com.assignment.social.entity.User;
import com.assignment.social.service.UserBotService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class UserBotController {

    private final UserBotService userBotService;

    // ===== USERS =====

    @PostMapping("/users")
    public ResponseEntity<ApiResponse<User>> createUser(@Valid @RequestBody Dtos.CreateUserRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(userBotService.createUser(req), "User created"));
    }

    @GetMapping("/users")
    public ResponseEntity<ApiResponse<List<User>>> getAllUsers() {
        return ResponseEntity.ok(ApiResponse.success(userBotService.getAllUsers(), "Users fetched"));
    }

    @GetMapping("/users/{id}")
    public ResponseEntity<ApiResponse<User>> getUser(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(userBotService.getUser(id), "User fetched"));
    }

    // ===== BOTS =====

    @PostMapping("/bots")
    public ResponseEntity<ApiResponse<Bot>> createBot(@Valid @RequestBody Dtos.CreateBotRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(userBotService.createBot(req), "Bot created"));
    }

    @GetMapping("/bots")
    public ResponseEntity<ApiResponse<List<Bot>>> getAllBots() {
        return ResponseEntity.ok(ApiResponse.success(userBotService.getAllBots(), "Bots fetched"));
    }

    @GetMapping("/bots/{id}")
    public ResponseEntity<ApiResponse<Bot>> getBot(@PathVariable Long id) {
        return ResponseEntity.ok(ApiResponse.success(userBotService.getBot(id), "Bot fetched"));
    }
}
