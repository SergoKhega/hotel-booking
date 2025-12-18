package com.example.hotel.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RoomDto {
    private Long id;
    private Long hotelId;
    private String number;
    private boolean available;
    private long timesBooked;
}