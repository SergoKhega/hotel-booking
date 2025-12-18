package com.example.booking.mapper;

import com.example.booking.dto.BookingResponse;
import com.example.booking.model.Booking;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface BookingMapper {
    @Mapping(target = "status", expression = "java(b.getStatus().name())")
    BookingResponse toDto(Booking b);
}