package com.pratham.livo.entity;

import com.pratham.livo.enums.IntelligenceSyncStatus;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Getter
@Setter
@AllArgsConstructor
@NoArgsConstructor
@Builder
@Table(
        name = "review",
        indexes = {
                @Index(name = "idx_review_hotel_created", columnList = "hotel_id, created_at DESC"),
                @Index(name = "idx_review_processed", columnList = "processed")
                // Partial index 'idx_review_pending_created' is managed via DB migration
        }
)
public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "hotel_id", nullable = false)
    @ToString.Exclude
    private Hotel hotel;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "booking_id", nullable = false, unique = true)
    private Booking booking;

    @Column(nullable = false)
    private Integer rating;

    @Column(columnDefinition = "TEXT", nullable = false)
    private String text;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(nullable = false)
    @Builder.Default
    private Boolean processed = false;

    @Column(name = "intelligence_sync_status", nullable = false)
    @Builder.Default
    @Enumerated(EnumType.STRING)
    private IntelligenceSyncStatus intelligenceSyncStatus = IntelligenceSyncStatus.PENDING;

    @Column(name = "sync_attempts", nullable = false)
    @Builder.Default
    private Integer syncAttempts = 0;

    @Column(name = "next_retry_at")
    private LocalDateTime nextRetryAt;
}
