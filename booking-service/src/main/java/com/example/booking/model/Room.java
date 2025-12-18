package com.example.booking.model;

import lombok.Data;

@Data
public class Room {
    private Long id;
    private Long hotelId;
    private String number;
    private boolean available;
    private long timesBooked;
}
