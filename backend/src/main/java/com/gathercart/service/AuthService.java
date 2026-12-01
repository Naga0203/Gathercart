package com.gathercart.service;

import com.gathercart.dto.AuthResponse;
import com.gathercart.dto.LoginRequest;
import com.gathercart.dto.RegisterRequest;
import com.gathercart.dto.UpdateProfileRequest;
import com.gathercart.dto.UserProfileResponse;
import com.gathercart.entity.User;
import com.gathercart.entity.UserAddress;
import com.gathercart.entity.UserRole;
import com.gathercart.exception.BusinessException;
import com.gathercart.repository.UserAddressRepository;
import com.gathercart.repository.UserRepository;
import com.gathercart.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthService {

    private static final Pattern PINCODE_PATTERN = Pattern.compile("\\b(\\d{6})\\b");

    private final UserRepository userRepository;
    private final UserAddressRepository userAddressRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request.getAgreedToTerms() == null || !request.getAgreedToTerms()) {
            throw new BusinessException("You must agree to the terms to register");
        }

        if (userRepository.existsByEmail(request.getEmail().toLowerCase().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already registered");
        }
        if (userRepository.existsByPhone(request.getPhone().trim())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phone number is already registered");
        }

        String handoverPref = (request.getHandoverPreference() != null && !request.getHandoverPreference().isBlank())
                ? request.getHandoverPreference().trim()
                : null;

        User user = User.builder()
                .fullName(request.getFullName())
                .email(request.getEmail().toLowerCase().trim())
                .phone(request.getPhone().trim())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .clusterId(request.getClusterId() != null ? request.getClusterId() : 1L)
                .handoverPreference(handoverPref)
                .role(UserRole.CUSTOMER)
                .isActive(true)
                .penaltyCount(0)
                .build();

        user = userRepository.save(user);

        if (request.getAddressLine1() != null && !request.getAddressLine1().isBlank()) {
            String addr1 = request.getAddressLine1().trim();
            String addr2 = (request.getAddressLine2() != null && !request.getAddressLine2().isBlank())
                    ? request.getAddressLine2().trim()
                    : null;
            userAddressRepository.save(UserAddress.builder()
                    .user(user)
                    .label("Home")
                    .addressLine1(addr1)
                    .addressLine2(addr2)
                    .pincode(extractPincode(addr1, addr2))
                    .isDefault(true)
                    .build());
        }
        log.info("Registered new user: {} (ID: {})", user.getEmail(), user.getId());

        String token = jwtService.generateToken(
                Map.of("userId", user.getId(), "role", user.getRole().name()),
                user.getEmail()
        );

        return AuthResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .role(user.getRole().name())
                .token(token)
                .build();
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getEmail().toLowerCase().trim(),
                            request.getPassword()
                    )
            );
        } catch (BadCredentialsException e) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }

        User user = userRepository.findByEmail(request.getEmail().toLowerCase().trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));

        if (!user.getIsActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account is deactivated. Please contact support.");
        }

        String token = jwtService.generateToken(
                Map.of("userId", user.getId(), "role", user.getRole().name()),
                user.getEmail()
        );

        return AuthResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .role(user.getRole().name())
                .token(token)
                .build();
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentUser(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        return toProfileResponse(user);
    }

    @Transactional
    public UserProfileResponse updateProfile(String email, UpdateProfileRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found"));

        // Check phone uniqueness if changed
        String newPhone = request.getPhone().trim();
        if (!newPhone.equals(user.getPhone()) && userRepository.existsByPhone(newPhone)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Phone number is already registered");
        }

        user.setFullName(request.getFullName().trim());
        user.setPhone(newPhone);
        user = userRepository.save(user);
        log.info("Updated profile for user: {} (ID: {})", user.getEmail(), user.getId());

        return toProfileResponse(user);
    }

    private UserProfileResponse toProfileResponse(User user) {
        return UserProfileResponse.builder()
                .id(user.getId())
                .fullName(user.getFullName())
                .email(user.getEmail())
                .phone(user.getPhone())
                .role(user.getRole().name())
                .clusterId(user.getClusterId())
                .handoverPreference(user.getHandoverPreference())
                .penaltyCount(user.getPenaltyCount())
                .isActive(user.getIsActive())
                .build();
    }

    private String extractPincode(String addressLine1, String addressLine2) {
        for (String part : new String[] { addressLine2, addressLine1 }) {
            if (part != null) {
                Matcher matcher = PINCODE_PATTERN.matcher(part);
                if (matcher.find()) {
                    return matcher.group(1);
                }
            }
        }
        return "500081";
    }
}

