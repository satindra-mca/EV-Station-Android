package com.example.ev_station.model.response;

import java.math.BigDecimal;

/**
 * Represents booking history and detailed booking
 * information returned by the backend.
 */
public class BookingHistoryResponse {

    private Long bookingId;

    // Charging station details
    private Long stationId;
    private String cpoName;
    private String location;
    private String cityVillage;

    // Charger details
    private Long chargerId;
    private String chargerType;

    // Connector details
    private Long connectorId;
    private Integer connectorNumber;

    // Booking time
    private String startTime;
    private String endTime;

    // Payment and amount details
    private BigDecimal estimatedAmount;
    private BigDecimal advanceAmount;
    private BigDecimal finalAmount;

    // Booking and payment status
    private String status;
    private String paymentStatus;

    // Cancellation details
    private BigDecimal cancellationCharge;
    private BigDecimal refundAmount;

    // Timestamps
    private String createdAt;
    private String cancelledAt;

    public Long getBookingId() {
        return bookingId;
    }

    public Long getStationId() {
        return stationId;
    }

    public String getCpoName() {
        return cpoName;
    }

    public String getLocation() {
        return location;
    }

    public String getCityVillage() {
        return cityVillage;
    }

    public Long getChargerId() {
        return chargerId;
    }

    public String getChargerType() {
        return chargerType;
    }

    public Long getConnectorId() {
        return connectorId;
    }

    public Integer getConnectorNumber() {
        return connectorNumber;
    }

    public String getStartTime() {
        return startTime;
    }

    public String getEndTime() {
        return endTime;
    }

    public BigDecimal getEstimatedAmount() {
        return estimatedAmount;
    }

    public BigDecimal getAdvanceAmount() {
        return advanceAmount;
    }

    public BigDecimal getFinalAmount() {
        return finalAmount;
    }

    public String getStatus() {
        return status;
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public BigDecimal getCancellationCharge() {
        return cancellationCharge;
    }

    public BigDecimal getRefundAmount() {
        return refundAmount;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getCancelledAt() {
        return cancelledAt;
    }
}
