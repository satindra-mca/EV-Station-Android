package com.example.ev_station.model.request;

/**
 * Represents a request to cancel an existing booking.
 */
public class BookingCancellationRequest {

    private final String reason;

    public BookingCancellationRequest(String reason) {
        this.reason = reason;
    }

    public String getReason() {
        return reason;
    }
}
