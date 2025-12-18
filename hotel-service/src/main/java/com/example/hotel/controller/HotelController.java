package com.example.hotel.controller;

import com.example.hotel.dto.ConfirmAvailabilityRequest;
import com.example.hotel.dto.CreateHotelRequest;
import com.example.hotel.dto.CreateRoomRequest;
import com.example.hotel.dto.RoomDto;
import com.example.hotel.mapper.RoomMapper;
import com.example.hotel.model.Hotel;
import com.example.hotel.model.Room;
import com.example.hotel.service.HotelServiceLogic;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class HotelController {

    private final HotelServiceLogic service;
    private final RoomMapper roomMapper;

    @PostMapping("/hotels")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Hotel> createHotel(@Valid @RequestBody CreateHotelRequest req) {
        return ResponseEntity.ok(service.addHotel(req));
    }

    @PostMapping("/rooms")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<RoomDto> createRoom(@RequestBody CreateRoomRequest req) {
        Room room = service.addRoom(req);
        return ResponseEntity.ok(roomMapper.toDto(room));
    }

    @GetMapping("/hotels")
    public ResponseEntity<List<Hotel>> listHotels() {
        return ResponseEntity.ok(service.listHotels());
    }

    @GetMapping("/rooms")
    public ResponseEntity<List<RoomDto>> listRooms(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        List<Room> rooms = service.listFreeRooms(start, end);
        return ResponseEntity.ok(rooms.stream().map(roomMapper::toDto).toList());
    }

    @GetMapping("/rooms/recommend")
    public ResponseEntity<List<RoomDto>> recommend(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end
    ) {
        List<Room> rooms = service.recommendRooms(start, end);
        return ResponseEntity.ok(rooms.stream().map(roomMapper::toDto).toList());
    }

    // INTERNAL
    @PostMapping("/rooms/{id}/confirm-availability")
    @PreAuthorize("hasRole('SERVICE')")
    public ResponseEntity<Void> confirm(
            @PathVariable Long id,
            @RequestBody ConfirmAvailabilityRequest req
    ) {
        service.confirmAvailability(id, req);
        return ResponseEntity.ok().build();
    }

    // INTERNAL
    @PostMapping("/rooms/{id}/release")
    @PreAuthorize("hasRole('SERVICE')")
    public ResponseEntity<Void> release(
            @PathVariable Long id,
            @RequestParam(required = false) String requestId,
            @RequestParam(required = false) String bookingId
    ) {
        service.releaseLock(id, requestId, bookingId);
        return ResponseEntity.ok().build();
    }
}