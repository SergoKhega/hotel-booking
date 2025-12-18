package com.example.booking.dto;

import lombok.Data;
import lombok.Builder;
import org.antlr.v4.runtime.misc.NotNull;

import java.time.LocalDate;

@Data
public class BookingRequest {
    private Long roomId;
    private boolean autoSelect;
    @NotNull
    private LocalDate startDate;
    @NotNull
    private LocalDate endDate;
    private String requestId;
}
