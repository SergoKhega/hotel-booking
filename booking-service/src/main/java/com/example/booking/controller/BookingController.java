package com.example.booking.controller;

import com.example.booking.dto.BookingRequest;
import com.example.booking.dto.BookingResponse;
import com.example.booking.service.BookingServiceLogic;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BookingController {

    private final BookingServiceLogic service;

    @PostMapping("/booking")
    public ResponseEntity<BookingResponse> create(Authentication auth, @RequestBody BookingRequest req) {
        return ResponseEntity.ok(service.create(auth, req));
    }

    @GetMapping("/bookings")
    public ResponseEntity<List<BookingResponse>> list(Authentication auth) {
        return ResponseEntity.ok(service.listForUser(auth));
    }

    @GetMapping("/booking/{id}")
    public ResponseEntity<BookingResponse> get(Authentication auth, @PathVariable Long id) {
        return service.getOne(auth, id).map(ResponseEntity::ok).orElse(ResponseEntity.notFound().build());
    }

    @DeleteMapping("/booking/{id}")
    public ResponseEntity<Void> cancel(Authentication auth, @PathVariable Long id) {
        service.cancel(auth, id);
        return ResponseEntity.noContent().build();
    }
}