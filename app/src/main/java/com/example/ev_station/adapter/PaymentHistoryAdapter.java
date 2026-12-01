package com.example.ev_station.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ev_station.R;
import com.example.ev_station.model.response.BookingHistoryResponse;
import com.example.ev_station.utils.PaymentHistoryCalculator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Displays simulated payment history records
 * using existing booking history data.
 */
public class PaymentHistoryAdapter extends
        RecyclerView.Adapter<PaymentHistoryAdapter.PaymentViewHolder> {

    private final List<BookingHistoryResponse> payments =
            new ArrayList<>();

    /**
     * Updates the payment history list.
     */
    public void setPayments(
            List<BookingHistoryResponse> bookings) {

        List<BookingHistoryResponse> filteredPayments =
                PaymentHistoryCalculator.filterPaidBookings(bookings);

        payments.clear();
        payments.addAll(filteredPayments);

        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public PaymentViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        View view = LayoutInflater
                .from(parent.getContext())
                .inflate(
                        R.layout.item_payment_history,
                        parent,
                        false
                );

        return new PaymentViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull PaymentViewHolder holder,
            int position) {

        BookingHistoryResponse payment =
                payments.get(position);

        Context context = holder.itemView.getContext();

        // Booking ID
        if (payment.getBookingId() != null) {

            holder.tvBookingId.setText(
                    context.getString(
                            R.string.payment_history_booking_id,
                            payment.getBookingId()
                    )
            );

        } else {

            holder.tvBookingId.setText("—");
        }

        // Charging station information
        holder.tvStationName.setText(
                safeText(payment.getCpoName())
        );

        holder.tvLocation.setText(
                formatLocation(payment)
        );

        // Booking creation date
        holder.tvCreatedAt.setText(
                context.getString(
                        R.string.payment_history_created_at,
                        formatDate(payment.getCreatedAt())
                )
        );

        // Payment amounts
        holder.tvAdvanceAmount.setText(
                formatAmount(payment.getAdvanceAmount())
        );

        holder.tvRefundAmount.setText(
                formatAmount(payment.getRefundAmount())
        );

        holder.tvCancellationCharge.setText(
                formatAmount(payment.getCancellationCharge())
        );

        // Payment status
        bindPaymentStatus(
                holder,
                payment.getPaymentStatus()
        );
    }

    @Override
    public int getItemCount() {

        return payments.size();
    }

    /**
     * Displays payment status with appropriate color.
     */
    private void bindPaymentStatus(
            PaymentViewHolder holder,
            String status) {

        Context context = holder.itemView.getContext();

        int textColor;
        int textResource;

        if ("PAID".equals(status)) {

            textResource =
                    R.string.payment_history_status_paid;

            textColor = R.color.ev_success;

        } else if ("REFUNDED".equals(status)) {

            textResource =
                    R.string.payment_history_status_refunded;

            textColor = R.color.ev_success;

        } else if ("PARTIALLY_REFUNDED".equals(status)) {

            textResource =
                    R.string.payment_history_status_partial;

            textColor = R.color.ev_warning;

        } else {

            holder.tvPaymentStatus.setText(
                    safeText(status)
            );

            holder.tvPaymentStatus.setTextColor(
                    ContextCompat.getColor(
                            context,
                            R.color.ev_text_secondary
                    )
            );

            return;
        }

        holder.tvPaymentStatus.setText(textResource);

        holder.tvPaymentStatus.setTextColor(
                ContextCompat.getColor(
                        context,
                        textColor
                )
        );
    }

    /**
     * Formats monetary values with two decimal places.
     */
    private String formatAmount(BigDecimal amount) {

        BigDecimal safeAmount =
                amount == null
                        ? BigDecimal.ZERO
                        : amount;

        return "₹" + safeAmount
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString();
    }

    /**
     * Formats the station location.
     */
    private String formatLocation(
            BookingHistoryResponse payment) {

        String location = payment.getLocation();
        String city = payment.getCityVillage();

        boolean hasLocation =
                location != null
                        && !location.trim().isEmpty();

        boolean hasCity =
                city != null
                        && !city.trim().isEmpty();

        if (hasLocation && hasCity) {

            if (location.toLowerCase(Locale.ROOT)
                    .contains(city.toLowerCase(Locale.ROOT))) {

                return location;
            }

            return location + ", " + city;
        }

        if (hasLocation) {

            return location;
        }

        if (hasCity) {

            return city;
        }

        return "—";
    }

    /**
     * Formats the booking creation date.
     * Compatible with minimum Android API 25.
     */
    private String formatDate(String dateTime) {

        if (dateTime == null || dateTime.length() < 10) {

            return "—";
        }

        try {

            SimpleDateFormat inputFormat =
                    new SimpleDateFormat(
                            "yyyy-MM-dd",
                            Locale.ENGLISH
                    );

            inputFormat.setLenient(false);

            SimpleDateFormat outputFormat =
                    new SimpleDateFormat(
                            "dd MMM yyyy",
                            Locale.ENGLISH
                    );

            Date date = inputFormat.parse(
                    dateTime.substring(0, 10)
            );

            return date == null
                    ? "—"
                    : outputFormat.format(date);

        } catch (Exception exception) {

            return "—";
        }
    }

    /**
     * Handles nullable text fields.
     */
    private String safeText(String value) {

        return value == null || value.trim().isEmpty()
                ? "—"
                : value;
    }

    /**
     * Holds payment item views.
     */
    static class PaymentViewHolder
            extends RecyclerView.ViewHolder {

        final TextView tvBookingId;
        final TextView tvPaymentStatus;
        final TextView tvStationName;
        final TextView tvLocation;
        final TextView tvCreatedAt;
        final TextView tvAdvanceAmount;
        final TextView tvRefundAmount;
        final TextView tvCancellationCharge;

        PaymentViewHolder(@NonNull View itemView) {

            super(itemView);

            tvBookingId = itemView.findViewById(
                    R.id.tvPaymentBookingId
            );

            tvPaymentStatus = itemView.findViewById(
                    R.id.tvPaymentStatus
            );

            tvStationName = itemView.findViewById(
                    R.id.tvPaymentStationName
            );

            tvLocation = itemView.findViewById(
                    R.id.tvPaymentLocation
            );

            tvCreatedAt = itemView.findViewById(
                    R.id.tvPaymentCreatedAt
            );

            tvAdvanceAmount = itemView.findViewById(
                    R.id.tvPaymentAdvanceAmount
            );

            tvRefundAmount = itemView.findViewById(
                    R.id.tvPaymentRefundAmount
            );

            tvCancellationCharge = itemView.findViewById(
                    R.id.tvPaymentCancellationCharge
            );
        }
    }
}
