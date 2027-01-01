package com.dsavault.controller;

import com.dsavault.domain.entity.User;
import com.dsavault.domain.enums.AccountStatus;
import com.dsavault.dto.AuthDto.UserProfileResponse;
import com.dsavault.exception.ApiException;
import com.dsavault.repository.UserRepository;
import com.dsavault.service.UserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final UserRepository userRepository;
    private final UserService userService;

    public AdminController(UserRepository userRepository, UserService userService) {
        this.userRepository = userRepository;
        this.userService = userService;
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserProfileResponse>> listUsers() {
        List<UserProfileResponse> users = userRepository.findAll().stream()
                .map(userService::toProfile)
                .toList();
        return ResponseEntity.ok(users);
    }

    @PatchMapping("/users/{id}/status")
    public ResponseEntity<UserProfileResponse> updateAccountStatus(
            @PathVariable UUID id,
            @RequestBody Map<String, String> body) {
        String rawStatus = body.get("accountStatus");
        if (rawStatus == null || rawStatus.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "accountStatus is required");
        }
        AccountStatus status;
        try {
            status = AccountStatus.valueOf(rawStatus.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid accountStatus");
        }
        User target = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "User not found"));
        target.setAccountStatus(status);
        target = userRepository.save(target);
        return ResponseEntity.ok(userService.toProfile(target));
    }
}
