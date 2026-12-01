
package com.example.ev_station.utils;

import com.example.ev_station.model.response.BookingHistoryResponse;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Calculates simulated payment history totals
 * using existing booking history data.
 *
 * No real financial transactions are processed.
 */
public final class PaymentHistoryCalculator {

    private PaymentHistoryCalculator() {
        // Prevent utility class instantiation.
    }

    /**
     * Checks whether a booking contains a completed
     * simulated advance payment.
     */
    public static boolean isPaidBooking(
            BookingHistoryResponse booking) {

        if (booking == null) {
            return false;
        }

        String paymentStatus = booking.getPaymentStatus();

        return "PAID".equals(paymentStatus)
                || "REFUNDED".equals(paymentStatus)
                || "PARTIALLY_REFUNDED".equals(paymentStatus);
    }

    /**
     * Returns bookings with completed simulated payments.
     */
    public static List<BookingHistoryResponse> filterPaidBookings(
            List<BookingHistoryResponse> bookings) {

        List<BookingHistoryResponse> paidBookings =
                new ArrayList<>();

        if (bookings == null) {
            return paidBookings;
        }

        for (BookingHistoryResponse booking : bookings) {

            if (isPaidBooking(booking)) {
                paidBookings.add(booking);
            }
        }

        return paidBookings;
    }

    /**
     * Calculates the total simulated advance amount paid.
     */
    public static BigDecimal calculateTotalPaid(
            List<BookingHistoryResponse> bookings) {

        BigDecimal total = BigDecimal.ZERO;

        for (BookingHistoryResponse booking :
                filterPaidBookings(bookings)) {

            total = total.add(
                    safeAmount(booking.getAdvanceAmount())
            );
        }

        return formatAmount(total);
    }

    /**
     * Calculates the total simulated refunded amount.
     */
    public static BigDecimal calculateTotalRefunded(
            List<BookingHistoryResponse> bookings) {

        BigDecimal total = BigDecimal.ZERO;

        for (BookingHistoryResponse booking :
                filterPaidBookings(bookings)) {

            total = total.add(
                    safeAmount(booking.getRefundAmount())
            );
        }

        return formatAmount(total);
    }

    /**
     * Calculates the net simulated amount paid
     * after deducting refunds.
     */
    public static BigDecimal calculateNetPaid(
            List<BookingHistoryResponse> bookings) {

        BigDecimal totalPaid =
                calculateTotalPaid(bookings);

        BigDecimal totalRefunded =
                calculateTotalRefunded(bookings);

        return formatAmount(
                totalPaid.subtract(totalRefunded)
        );
    }

    /**
     * Calculates the total cancellation charges.
     */
    public static BigDecimal calculateTotalCancellationCharges(
            List<BookingHistoryResponse> bookings) {

        BigDecimal total = BigDecimal.ZERO;

        for (BookingHistoryResponse booking :
                filterPaidBookings(bookings)) {

            total = total.add(
                    safeAmount(booking.getCancellationCharge())
            );
        }

        return formatAmount(total);
    }

    /**
     * Handles nullable monetary fields.
     */
    private static BigDecimal safeAmount(BigDecimal amount) {

        return amount == null
                ? BigDecimal.ZERO
                : amount;
    }

    /**
     * Maintains two decimal places for monetary values.
     */
    private static BigDecimal formatAmount(BigDecimal amount) {

        return amount.setScale(
                2,
                RoundingMode.HALF_UP
        );
    }
}
