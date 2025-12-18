package com.example.hotel.dto;

import lombok.Data;

import java.time.LocalDate;

@Data
public class ConfirmAvailabilityRequest {
    private LocalDate startDate;
    private LocalDate endDate;
    private String requestId;
    private String bookingId;
}