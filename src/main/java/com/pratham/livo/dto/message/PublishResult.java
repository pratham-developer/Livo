package com.pratham.livo.dto.message;

public record PublishResult(boolean acked, String failureReason) {

    public static PublishResult success() {
        return new PublishResult(true, null);
    }

    public static PublishResult failed(String reason) {
        return new PublishResult(false, reason);
    }
}
