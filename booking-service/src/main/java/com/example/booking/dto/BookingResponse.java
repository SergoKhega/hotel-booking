package com.example.booking.dto;

import com.example.booking.model.BookingStatus;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class BookingResponse {
    private Long id;
    private Long roomId;
    private BookingStatus status;
    private String requestId;
}
