package com.example.hotel.repository;

import com.example.hotel.model.Room;
import com.example.hotel.model.RoomLock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RoomLockRepository extends JpaRepository<RoomLock, Long> {

  Optional<RoomLock> findByRequestId(String requestId);

  List<RoomLock> findByRoomAndStatus(Room room, RoomLock.Status status);

  List<RoomLock> findByRoomAndStatusAndEndDateGreaterThanEqualAndStartDateLessThanEqual(
      Room room, RoomLock.Status status, LocalDate start, LocalDate end);

  Optional<RoomLock> findFirstByBookingIdAndStatus(String bookingId, RoomLock.Status status);

    @Modifying
    @Query("DELETE FROM RoomLock rl WHERE rl.expiresAt < :now")
    void deleteExpiredLocks(@Param("now") Instant now);

    @Query("SELECT rl FROM RoomLock rl WHERE rl.status = 'ACTIVE' AND rl.expiresAt < :now")
    List<RoomLock> findExpiredActiveLocks(@Param("now") Instant now);
}