package com.clinical.backend.controller;

import com.clinical.backend.dto.AuthRequest;
import com.clinical.backend.dto.AuthResponse;
import com.clinical.backend.dto.RegisterRequest;
import com.clinical.backend.entity.RefreshToken;
import com.clinical.backend.entity.User;
import com.clinical.backend.repository.UserRepository;
import com.clinical.backend.security.JwtUtil;
import com.clinical.backend.service.RefreshTokenService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RefreshTokenService refreshTokenService;

    @Value("${jwt.refresh-expiration}")
    private int refreshCookieMaxAgeSeconds;

    @Value("${app.cookie.secure:false}")
    private boolean cookieSecure;

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest request, HttpServletResponse response) {
        if (userRepository.existsByEmail(request.getEmail())) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Email is already taken!");
        }

        String assignedTenant = request.getTenantId();
        if (assignedTenant == null || assignedTenant.trim().isEmpty()) {
            assignedTenant = "TENANT-" + UUID.randomUUID().toString().substring(0, 8);
        }

        User user = User.builder()
                .name(request.getName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .role("ROLE_DOCTOR") // Defaulting to Doctor for this app
                .tenantId(assignedTenant)
                .build();

        userRepository.save(user);

        return buildAuthAndCookieResponse(user, response);
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody AuthRequest request, HttpServletResponse response) {
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.getEmail(), request.getPassword())
        );

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new RuntimeException("User not found"));

        return buildAuthAndCookieResponse(user, response);
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refreshToken(HttpServletRequest request, HttpServletResponse response) {
        String token = null;
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("refreshToken".equals(cookie.getName())) {
                    token = cookie.getValue();
                }
            }
        }

        if (token == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Refresh Token is missing");
        }

        Optional<RefreshToken> optionalRefreshToken = refreshTokenService.findByToken(token);
        if (optionalRefreshToken.isEmpty()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Refresh Token is invalid");
        }

        RefreshToken refreshToken = optionalRefreshToken.get();
        refreshTokenService.verifyExpiration(refreshToken);

        User user = refreshToken.getUser();
        String newAccessToken = jwtUtil.generateAccessToken(user.getEmail(), user.getTenantId(), user.getRole());

        AuthResponse res = AuthResponse.builder()
                .token(newAccessToken)
                .email(user.getEmail())
                .name(user.getName())
                .role(user.getRole())
                .tenantId(user.getTenantId())
                .build();

        return ResponseEntity.ok(res);
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request, HttpServletResponse response) {
        String token = null;
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if ("refreshToken".equals(cookie.getName())) {
                    token = cookie.getValue();
                }
            }
        }

        if (token != null) {
            refreshTokenService.findByToken(token).ifPresent(rt -> 
                refreshTokenService.deleteByUserId(rt.getUser().getId())
            );
        }

        ResponseCookie springCookie = ResponseCookie.from("refreshToken", null)
                .httpOnly(true)
                .secure(cookieSecure)
                .path("/api/v1/auth/refresh")
                .maxAge(0)
                .sameSite(cookieSecure ? "Strict" : "Lax")
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, springCookie.toString());

        return ResponseEntity.ok("Logged out successfully");
    }

    private ResponseEntity<?> buildAuthAndCookieResponse(User user, HttpServletResponse response) {
        String jwt = jwtUtil.generateAccessToken(user.getEmail(), user.getTenantId(), user.getRole());
        RefreshToken refreshToken = refreshTokenService.createRefreshToken(user.getId());

        ResponseCookie springCookie = ResponseCookie.from("refreshToken", refreshToken.getToken())
                .httpOnly(true)
                .secure(cookieSecure)                          // false in dev, true in prod
                .path("/api/v1/auth/refresh")
                .maxAge(refreshCookieMaxAgeSeconds / 1000)
                .sameSite(cookieSecure ? "Strict" : "Lax")    // Lax allows localhost HTTP
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, springCookie.toString());

        AuthResponse authResponse = AuthResponse.builder()
                .token(jwt)
                .email(user.getEmail())
                .name(user.getName())
                .role(user.getRole())
                .tenantId(user.getTenantId())
                .build();

        return ResponseEntity.ok(authResponse);
    }
}
