package com.pratham.livo.projection;

import java.time.LocalDateTime;

public interface PendingReviewProjection {
    Long getId();
    Long getHotelId();
    Long getBookingId();
    Integer getRating();
    String getText();
    LocalDateTime getCreatedAt();
}
