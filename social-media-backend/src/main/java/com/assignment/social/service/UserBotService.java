package com.assignment.social.service;

import com.assignment.social.dto.Dtos;
import com.assignment.social.entity.Bot;
import com.assignment.social.entity.User;
import com.assignment.social.exception.AppExceptions;
import com.assignment.social.repository.BotRepository;
import com.assignment.social.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class UserBotService {

    private final UserRepository userRepository;
    private final BotRepository botRepository;

    // ===== USER =====

    @Transactional
    public User createUser(Dtos.CreateUserRequest req) {
        if (userRepository.existsByUsername(req.getUsername())) {
            throw new AppExceptions.BadRequestException("Username already exists: " + req.getUsername());
        }
        User user = User.builder()
                .username(req.getUsername())
                .isPremium(req.getIsPremium())
                .build();
        return userRepository.save(user);
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    public User getUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("User not found: " + id));
    }

    // ===== BOT =====

    @Transactional
    public Bot createBot(Dtos.CreateBotRequest req) {
        Bot bot = Bot.builder()
                .name(req.getName())
                .personaDescription(req.getPersonaDescription())
                .build();
        return botRepository.save(bot);
    }

    public List<Bot> getAllBots() {
        return botRepository.findAll();
    }

    public Bot getBot(Long id) {
        return botRepository.findById(id)
                .orElseThrow(() -> new AppExceptions.ResourceNotFoundException("Bot not found: " + id));
    }
}
