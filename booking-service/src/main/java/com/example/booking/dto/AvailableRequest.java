package com.example.booking.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class AvailableRequest {
    private LocalDate startDate;
    private LocalDate endDate;
    private String requestId;
    private String bookingId;
}
