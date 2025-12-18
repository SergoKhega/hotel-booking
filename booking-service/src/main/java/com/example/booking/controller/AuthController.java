package com.example.booking.controller;

import com.example.booking.dto.AuthRequest;
import com.example.booking.dto.AuthResponse;
import com.example.booking.dto.RegisterRequest;
import com.example.booking.model.Role;
import com.example.booking.model.User;
import com.example.booking.repository.UserRepository;
import com.example.booking.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class AuthController {

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final PasswordEncoder encoder;

    // Регистрация пользователя: создаёт USER и возвращает JWT
    @PostMapping("/register")
    public AuthResponse register(@RequestBody RegisterRequest req) {
        if (userRepository.findByUsername(req.getUsername()).isPresent()) {
            throw new IllegalStateException("User exists");
        }
        User u = User.builder()
                .username(req.getUsername())
                .password(encoder.encode(req.getPassword()))
                .role(Role.USER)
                .build();
        u = userRepository.save(u);
        String token = jwtService.generateToken(String.valueOf(u.getId()), List.of("USER"), 3600);
        return new AuthResponse(token);
    }

    // Авторизация: проверка пароля и выдача JWT
    @PostMapping("/auth")
    public AuthResponse auth(@RequestBody AuthRequest req) {
        User u = userRepository.findByUsername(req.getUsername()).orElseThrow(() -> new IllegalStateException("Not found"));
        if (!encoder.matches(req.getPassword(), u.getPassword())) throw new IllegalStateException("Bad credentials");
        String role = u.getRole().name();
        String token = jwtService.generateToken(String.valueOf(u.getId()), List.of(role), 3600);
        return new AuthResponse(token);
    }
}