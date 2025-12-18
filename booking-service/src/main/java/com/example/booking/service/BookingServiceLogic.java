package com.example.booking.service;

import com.example.booking.dto.BookingRequest;
import com.example.booking.dto.BookingResponse;
import com.example.booking.dto.AvailableRequest;
import com.example.booking.model.Room;
import com.example.booking.mapper.BookingMapper;
import com.example.booking.model.Booking;
import com.example.booking.model.BookingStatus;
import com.example.booking.repository.BookingRepository;
import com.example.booking.security.JwtService;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.server.ResponseStatusException;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class BookingServiceLogic {

    private final BookingRepository bookingRepository;
    private final BookingMapper bookingMapper;
    private final WebClient.Builder webClientBuilder;
    private final JwtService jwtService;

    @Value("${app.http.retries:3}")
    private int retries;

    @Value("${app.http.timeout-seconds:10}")
    private int timeoutSeconds;

    public List<BookingResponse> listForUser(Authentication auth) {
        Long userId = Long.valueOf(auth.getName());
        log.debug("Listing bookings for user {}", userId);
        return bookingRepository.findByUserId(userId).stream()
                .map(bookingMapper::toDto)
                .toList();
    }

    public Optional<BookingResponse> getOne(Authentication auth, Long id) {
        Long userId = Long.valueOf(auth.getName());
        log.debug("Getting booking {} for user {}", id, userId);
        return bookingRepository.findById(id)
                .filter(b -> b.getUserId().equals(userId))
                .map(bookingMapper::toDto);
    }

    @Transactional
    public BookingResponse create(Authentication auth, BookingRequest req) {
        validateBookingRequest(req);

        Long userId = Long.valueOf(auth.getName());
        String requestId = req.getRequestId() != null ?
                req.getRequestId() : UUID.randomUUID().toString();

        // Идемпотентность
        Optional<Booking> existing = bookingRepository.findByUserIdAndRequestId(userId, requestId);
        if (existing.isPresent()) {
            log.info("Idempotent request, returning existing booking {}", existing.get().getId());
            return bookingMapper.toDto(existing.get());
        }

        Long roomId = req.getRoomId();
        if (req.isAutoSelect()) {
            roomId = pickRoom(req);
            if (roomId == null) {
                log.warn("No rooms available for auto-selection");
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No rooms available");
            }
            log.debug("Auto-selected room {}", roomId);
        }

        // 1) Локальная транзакция: создаём PENDING
        Booking booking = Booking.builder()
                .userId(userId)
                .roomId(roomId)
                .startDate(req.getStartDate())
                .endDate(req.getEndDate())
                .status(BookingStatus.PENDING)
                .createdAt(Instant.now())
                .requestId(requestId)
                .build();
        booking = bookingRepository.save(booking);
        log.info("Created booking {} in PENDING status", booking.getId());

        try {
            // 2) Подтверждение доступности в Hotel Service
            confirmAvailability(booking);

            // Успех → CONFIRMED
            booking.setStatus(BookingStatus.CONFIRMED);
            bookingRepository.save(booking);
            log.info("Booking {} confirmed successfully", booking.getId());

            return bookingMapper.toDto(booking);
        } catch (Exception e) {
            // Ошибка → CANCELLED + компенсация (release)
            log.error("Booking {} failed: {}", booking.getId(), e.getMessage());

            try {
                releaseRoom(booking);
            } catch (Exception releaseEx) {
                log.warn("Failed to release room for booking {}: {}",
                        booking.getId(), releaseEx.getMessage());
            }

            booking.setStatus(BookingStatus.CANCELLED);
            bookingRepository.save(booking);

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Booking failed: " + e.getMessage(),
                    e
            );
        }
    }

    @Transactional
    public void cancel(Authentication auth, Long id) {
        Long userId = Long.valueOf(auth.getName());
        log.info("Cancelling booking {} for user {}", id, userId);

        Booking booking = bookingRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));

        if (!booking.getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Not permitted");
        }

        if (booking.getStatus() == BookingStatus.CONFIRMED) {
            try {
                releaseRoom(booking);
                log.info("Released room for booking {}", booking.getId());
            } catch (Exception e) {
                log.error("Failed to release room for booking {}: {}", booking.getId(), e.getMessage());
            }
        }

        booking.setStatus(BookingStatus.CANCELLED);
        bookingRepository.save(booking);
        log.info("Booking {} cancelled", booking.getId());
    }

    private void validateBookingRequest(BookingRequest req) {
        if (req.getStartDate() == null || req.getEndDate() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dates are required");
        }

        if (req.getStartDate().isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must be in the future");
        }

        if (!req.getEndDate().isAfter(req.getStartDate())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date must be after start date");
        }

        if (!req.isAutoSelect() && req.getRoomId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Room ID is required when autoSelect is false");
        }
    }

    private Long pickRoom(BookingRequest req) {
        String token = internalServiceToken();

        try {
            Room[] rooms = webClientBuilder.build()
                    .get()
                    .uri("lb://hotel-service/api/rooms/recommend?start={s}&end={e}",
                            req.getStartDate(), req.getEndDate())
                    .headers(h -> h.setBearerAuth(token))
                    .retrieve()
                    .bodyToMono(Room[].class)
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .blockOptional()
                    .orElse(null);

            if (rooms == null || rooms.length == 0) {
                return null;
            }
            return rooms[0].getId();
        } catch (Exception e) {
            log.error("Failed to pick room: {}", e.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Hotel service unavailable"
            );
        }
    }

    private void confirmAvailability(Booking booking) {
        String token = internalServiceToken();
        AvailableRequest body = new AvailableRequest();
        body.setStartDate(booking.getStartDate());
        body.setEndDate(booking.getEndDate());
        body.setRequestId(booking.getRequestId());
        body.setBookingId(String.valueOf(booking.getId()));

        try {
            webClientBuilder.build()
                    .post()
                    .uri("lb://hotel-service/api/rooms/{id}/confirm-availability", booking.getRoomId())
                    .headers(h -> h.setBearerAuth(token))
                    .bodyValue(body)
                    .retrieve()
                    .onStatus(
                            status -> status.is4xxClientError(),
                            response -> response.bodyToMono(String.class)
                                    .map(bodyMsg -> new ResponseStatusException(
                                            HttpStatus.BAD_REQUEST,
                                            "Hotel service rejected: " + bodyMsg
                                    ))
                    )
                    .onStatus(
                            status -> status.is5xxServerError(),
                            response -> response.bodyToMono(String.class)
                                    .map(bodyMsg -> new ResponseStatusException(
                                            HttpStatus.SERVICE_UNAVAILABLE,
                                            "Hotel service error: " + bodyMsg
                                    ))
                    )
                    .toBodilessEntity()
                    .retryWhen(Retry.backoff(retries, Duration.ofMillis(200)))
                    .timeout(Duration.ofSeconds(timeoutSeconds))
                    .block();

            log.debug("Availability confirmed for booking {}", booking.getId());
        } catch (Exception e) {
            log.error("Failed to confirm availability for booking {}: {}", booking.getId(), e.getMessage());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Failed to confirm room availability: " + e.getMessage()
            );
        }
    }

    private void releaseRoom(Booking booking) {
        String token = internalServiceToken();

        try {
            webClientBuilder.build()
                    .post()
                    .uri("lb://hotel-service/api/rooms/{id}/release?requestId={reqId}",
                            booking.getRoomId(), booking.getRequestId())
                    .headers(h -> h.setBearerAuth(token))
                    .retrieve()
                    .toBodilessEntity()
                    .timeout(Duration.ofSeconds(5))
                    .blockOptional();

            log.debug("Room released for booking {}", booking.getId());
        } catch (Exception e) {
            log.warn("Failed to release room for booking {}: {}", booking.getId(), e.getMessage());
            // Не бросаем исключение дальше, т.к. это компенсирующее действие
        }
    }

    private String internalServiceToken() {
        return jwtService.generateToken("booking-service", List.of("SERVICE"), 3600);
    }
}