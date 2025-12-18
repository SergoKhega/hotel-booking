package com.example.hotel.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class CreateRoomRequest {
    @NotNull
    private Long hotelId;

    @NotBlank
    @Pattern(regexp = "^[A-Z0-9-]+$")
    private String number;
    private boolean available = true;
}