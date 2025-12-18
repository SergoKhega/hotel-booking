package com.example.booking.controller;

import com.example.booking.model.Role;
import com.example.booking.model.User;
import com.example.booking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class RoleController {

    private final UserRepository userRepository;
    private final PasswordEncoder encoder;

    @PostMapping
    public User create(@RequestBody User u) {
        u.setId(null);
        u.setPassword(encoder.encode(u.getPassword()));
        if (u.getRole() == null) u.setRole(Role.USER);
        return userRepository.save(u);
    }

    @PatchMapping
    public User update(@RequestBody User u) {
        User existing = userRepository.findById(u.getId()).orElseThrow();
        if (u.getUsername() != null) existing.setUsername(u.getUsername());
        if (u.getPassword() != null) existing.setPassword(encoder.encode(u.getPassword()));
        if (u.getRole() != null) existing.setRole(u.getRole());
        return userRepository.save(existing);
    }

    @DeleteMapping
    public void delete(@RequestParam Long id) {
        userRepository.deleteById(id);
    }
}