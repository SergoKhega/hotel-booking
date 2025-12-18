package com.example.hotel.service;

import com.example.hotel.dto.ConfirmAvailabilityRequest;
import com.example.hotel.dto.CreateHotelRequest;
import com.example.hotel.dto.CreateRoomRequest;
import com.example.hotel.model.Hotel;
import com.example.hotel.model.Room;
import com.example.hotel.model.RoomLock;
import com.example.hotel.repository.HotelRepository;
import com.example.hotel.repository.RoomLockRepository;
import com.example.hotel.repository.RoomRepository;
import jakarta.persistence.LockModeType;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class HotelServiceLogic {

    private final HotelRepository hotelRepository;
    private final RoomRepository roomRepository;
    private final RoomLockRepository lockRepository;

    @Transactional
    public Hotel addHotel(CreateHotelRequest r) {
        Hotel h = Hotel.builder()
                .name(r.getName())
                .address(r.getAddress())
                .build();
        return hotelRepository.save(h);
    }

    @Transactional
    public Room addRoom(CreateRoomRequest r) {
        Hotel h = hotelRepository.findById(r.getHotelId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Hotel not found"));

        Room room = Room.builder()
                .hotel(h)
                .number(r.getNumber())
                .available(r.isAvailable())
                .timesBooked(0)
                .build();
        return roomRepository.save(room);
    }

    public List<Hotel> listHotels() {
        return hotelRepository.findAll();
    }

    @Transactional()
    public List<Room> listFreeRooms(LocalDate start, LocalDate end) {
        validateDates(start, end);
        return roomRepository.findFreeRooms(start, end);
    }

    @Transactional()
    public List<Room> recommendRooms(LocalDate start, LocalDate end) {
        validateDates(start, end);
        List<Room> freeRooms = roomRepository.findFreeRooms(start, end);
        return freeRooms.stream()
                .sorted(Comparator.comparingLong(Room::getTimesBooked)
                        .thenComparing(Room::getId))
                .toList();
    }

    @Transactional
    public void confirmAvailability(Long roomId, ConfirmAvailabilityRequest req) {
        validateDates(req.getStartDate(), req.getEndDate());

        // Идемпотентность
        if (lockRepository.findByRequestId(req.getRequestId()).isPresent()) {
            log.info("Duplicate request id: {}", req.getRequestId());
            return;
        }

        // Пессимистичная блокировка для предотвращения race condition
        Room room = roomRepository.findByIdWithLock(roomId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room not found"));

        if (!room.isAvailable()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Room is not available");
        }

        // Проверка пересечений с блокировками
        boolean isFree = lockRepository
                .findByRoomAndStatusAndEndDateGreaterThanEqualAndStartDateLessThanEqual(
                        room, RoomLock.Status.LOCKED,
                        req.getStartDate(), req.getEndDate()
                ).isEmpty();

        if (!isFree) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Room is already booked for these dates");
        }

        // Создание блокировки
        RoomLock lock = RoomLock.builder()
                .room(room)
                .startDate(req.getStartDate())
                .endDate(req.getEndDate())
                .requestId(req.getRequestId())
                .bookingId(req.getBookingId())
                .status(RoomLock.Status.LOCKED)
                .build();
        lockRepository.save(lock);

        // Увеличиваем счетчик бронирований (историческая загруженность)
        room.setTimesBooked(room.getTimesBooked() + 1);
        roomRepository.save(room);

        log.info("Room {} locked for dates {} to {}", roomId, req.getStartDate(), req.getEndDate());
    }

    @Transactional
    public void releaseLock(Long roomId, String requestId, String bookingId) {
        RoomLock lock = null;

        if (requestId != null) {
            lock = lockRepository.findByRequestId(requestId).orElse(null);
        }
        if (lock == null && bookingId != null) {
            lock = lockRepository.findFirstByBookingIdAndStatus(bookingId, RoomLock.Status.LOCKED)
                    .orElse(null);
        }

        if (lock == null) {
            log.info("Lock not found for room {}, requestId {}, bookingId {}",
                    roomId, requestId, bookingId);
            return; // Идемпотентность
        }

        if (lock.getStatus() == RoomLock.Status.LOCKED) {
            lock.setStatus(RoomLock.Status.RELEASED);
            lockRepository.save(lock);
            log.info("Lock {} released for room {}", lock.getId(), roomId);
        }
    }

    private void validateDates(LocalDate start, LocalDate end) {
        if (start == null || end == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Dates are required");
        }

        if (start.isBefore(LocalDate.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Start date must be in the future");
        }

        if (!end.isAfter(start)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "End date must be after start date");
        }

        if (start.plusMonths(3).isBefore(end)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Booking period cannot exceed 3 months");
        }
    }
}