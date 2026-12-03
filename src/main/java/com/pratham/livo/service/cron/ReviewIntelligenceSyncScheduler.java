package com.pratham.livo.service.cron;

import com.pratham.livo.dto.message.PublishResult;
import com.pratham.livo.dto.message.ReviewCreatedMessage;
import com.pratham.livo.enums.IntelligenceSyncStatus;
import com.pratham.livo.projection.PendingReviewProjection;
import com.pratham.livo.repository.ReviewRepository;
import com.pratham.livo.service.MessagePublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReviewIntelligenceSyncScheduler {

    private final ReviewRepository reviewRepository;
    private final MessagePublisher messagePublisher;
    private final TransactionTemplate transactionTemplate;

    @Value("${livo.review-sync.batch-size:50}")
    private int batchSize;

    @Value("${livo.review-sync.max-batches-per-tick:10}")
    private int maxBatchesPerTick;

    @Value("${livo.review-sync.max-attempts:5}")
    private int maxAttempts;

    @Value("${livo.review-sync.base-backoff-seconds:10}")
    private long baseBackoffSeconds;

    @Value("${livo.review-sync.max-backoff-seconds:300}")
    private long maxBackoffSeconds;

    @Value("${livo.review-sync.confirm-timeout-seconds:5}")
    private long confirmTimeoutSeconds;

    @Scheduled(fixedDelayString = "${livo.review-sync.poll-delay-ms:2000}")
    public void syncPendingReviews() {
        for (int i = 0; i < maxBatchesPerTick; i++) {
            Integer fetchedCount = transactionTemplate.execute(status -> processBatch());
            if (fetchedCount == null || fetchedCount < batchSize) {
                break;
            }
        }
    }

    private int processBatch() {
        LocalDateTime now = LocalDateTime.now();
        List<PendingReviewProjection> batch = reviewRepository.findPendingBatchForUpdate(now, batchSize);
        if (batch.isEmpty()) {
            return 0;
        }

        // 1. Pipeline all publishes in this batch before waiting on broker confirms
        Map<Long, CompletableFuture<PublishResult>> inFlight = new LinkedHashMap<>(batch.size());
        for (PendingReviewProjection row : batch) {
            ReviewCreatedMessage message = toMessage(row);
            inFlight.put(row.getId(), messagePublisher.publishReviewCreated(message));
        }

        // 2. Collect acked vs failed review IDs under one shared batch deadline
        List<Long> ackedIds = new ArrayList<>();
        List<Long> failedIds = new ArrayList<>();
        long deadlineNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(confirmTimeoutSeconds);

        for (Map.Entry<Long, CompletableFuture<PublishResult>> entry : inFlight.entrySet()) {
            Long reviewId = entry.getKey();
            long remainingNanos = Math.max(0L, deadlineNanos - System.nanoTime());

            try {
                PublishResult result = entry.getValue().get(remainingNanos, TimeUnit.NANOSECONDS);
                if (result.acked()) {
                    ackedIds.add(reviewId);
                } else {
                    log.warn("Publish rejected for reviewId={}: {}", reviewId, result.failureReason());
                    failedIds.add(reviewId);
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                log.warn("Interrupted while waiting for confirm on reviewId={}", reviewId);
                break;
            } catch (Exception ex) {
                log.error("Timed out or failed waiting for confirm on reviewId={}", reviewId, ex);
                failedIds.add(reviewId);
            }
        }

        // 3. Apply bulk status updates inside the same lock-holding transaction
        if (!ackedIds.isEmpty()) {
            reviewRepository.markPublishedByIds(ackedIds, IntelligenceSyncStatus.PUBLISHED);
        }

        if (!failedIds.isEmpty()) {
            reviewRepository.recordFailedAttemptWithBackoff(
                    failedIds,
                    LocalDateTime.now(),
                    maxAttempts,
                    baseBackoffSeconds,
                    maxBackoffSeconds
            );
            log.warn("Recorded failed publish attempt with backoff for {} reviews (maxAttempts={})",
                    failedIds.size(), maxAttempts);
        }

        return batch.size();
    }

    private ReviewCreatedMessage toMessage(PendingReviewProjection row) {
        Instant occurredAt = row.getCreatedAt() != null
                ? row.getCreatedAt().atZone(ZoneId.systemDefault()).toInstant()
                : Instant.now();

        return new ReviewCreatedMessage(
                1,
                "evt-" + UUID.randomUUID(),
                "ReviewCreated",
                occurredAt,
                "review-" + row.getId(),
                "hotel-" + row.getHotelId(),
                "booking-" + row.getBookingId(),
                row.getRating(),
                row.getText()
        );
    }
}