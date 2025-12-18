package com.example.hotel.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;

@Entity
@Table(name = "room_locks", indexes = {
        @Index(name = "idx_roomlock_request", columnList = "requestId", unique = true),
        @Index(name = "idx_roomlock_booking", columnList = "bookingId")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoomLock {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "room_id")
    private Room room;

    private LocalDate startDate;
    private LocalDate endDate;

    private String requestId;
    private String bookingId;

    @Enumerated(EnumType.STRING)
    private Status status;

    public enum Status {LOCKED, RELEASED}
}