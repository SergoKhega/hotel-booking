package com.example.hotel.repository;

import com.example.hotel.model.Room;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RoomRepository extends JpaRepository<Room, Long> {
    @Query("SELECT r FROM Room r WHERE r.hotel.id = :hotelId AND r.available = true")
    List<Room> findAvailableByHotelId(@Param("hotelId") Long hotelId);

    @Query("SELECT r FROM Room r WHERE r.available = true")
    List<Room> findAllAvailable();

    @Query("SELECT COUNT(r) FROM Room r WHERE r.hotel.id = :hotelId")
    long countByHotelId(@Param("hotelId") Long hotelId);

    @Query("SELECT r FROM Room r WHERE r.available = true " +
            "AND NOT EXISTS (SELECT l FROM RoomLock l WHERE l.room = r " +
            "AND l.status = 'LOCKED' " +
            "AND l.endDate >= :start AND l.startDate <= :end)")
    List<Room> findFreeRooms(@Param("start") LocalDate start,
                             @Param("end") LocalDate end);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM Room r WHERE r.id = :id")
    Optional<Room> findByIdWithLock(@Param("id") Long id);
}