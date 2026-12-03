package com.pratham.livo.dto.message;

import java.time.Instant;

public record ReviewCreatedMessage(
        int schemaVersion,
        String eventId,
        String eventType,
        Instant occurredAt,
        String reviewId,
        String hotelId,
        String bookingId,
        Integer rating,
        String content
) {}