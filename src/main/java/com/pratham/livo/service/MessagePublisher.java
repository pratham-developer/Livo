package com.pratham.livo.service;

import com.pratham.livo.dto.message.*;

import java.util.concurrent.CompletableFuture;

public interface MessagePublisher {
    void publishEmail(EmailMessage emailMessage);
    void publishPaymentForWebhook(PaymentMessage paymentMessage);
    void publishRefund(RefundMessage refundMessage);
    void publishRefundUpdate(RefundUpdateMessage refundUpdateMessage);
    CompletableFuture<PublishResult> publishReviewCreated(ReviewCreatedMessage message);
}
