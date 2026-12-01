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

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Displays today's or tomorrow's bookings for an owner's station.
 */
public class OwnerBookingAdapter
        extends RecyclerView.Adapter<OwnerBookingAdapter.OwnerBookingViewHolder> {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.ENGLISH);

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("hh:mm a", Locale.ENGLISH);

    private final List<BookingHistoryResponse> bookings = new ArrayList<>();

    public void setBookings(List<BookingHistoryResponse> newBookings) {
        bookings.clear();
        if (newBookings != null) {
            for (BookingHistoryResponse booking : newBookings) {
                if (booking != null) {
                    bookings.add(booking);
                }
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public OwnerBookingViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater
                .from(parent.getContext())
                .inflate(
                        R.layout.item_owner_booking,
                        parent,
                        false
                );
        return new OwnerBookingViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull OwnerBookingViewHolder holder,
            int position
    ) {
        BookingHistoryResponse booking = bookings.get(position);
        Context context = holder.itemView.getContext();
        String unavailable = context.getString(R.string.booking_value_unavailable);

        holder.tvBookingId.setText(
                booking.getBookingId() != null
                        ? context.getString(
                                R.string.booking_id_label,
                                booking.getBookingId()
                        )
                        : unavailable
        );

        bindBookingStatus(holder.tvBookingStatus, booking.getStatus(), context);

        String chargerType = safeText(booking.getChargerType(), unavailable);
        int connectorNum = booking.getConnectorNumber() != null
                ? booking.getConnectorNumber()
                : 0;
        if (connectorNum > 0) {
            holder.tvChargerConnector.setText(
                    context.getString(
                            R.string.owner_booking_charger_connector,
                            chargerType,
                            connectorNum
                    )
            );
        } else {
            holder.tvChargerConnector.setText(chargerType);
        }

        bindBookingTime(holder, booking, unavailable);

        String paymentStatus = safeText(booking.getPaymentStatus(), unavailable);
        holder.tvPaymentStatus.setText(
                context.getString(
                        R.string.owner_booking_payment_status,
                        paymentStatus
                )
        );

        BigDecimal displayTotal = booking.getFinalAmount() != null
                ? booking.getFinalAmount()
                : booking.getEstimatedAmount();
        holder.tvEstimated.setText(
                formatAmount(context, displayTotal, unavailable)
        );
        holder.tvAdvance.setText(
                formatAmount(context, booking.getAdvanceAmount(), unavailable)
        );

        if (booking.getRefundAmount() != null
                || booking.getCancellationCharge() != null) {
            holder.tvRefundInfo.setVisibility(View.VISIBLE);
            holder.tvRefundInfo.setText(
                    context.getString(
                            R.string.owner_booking_refund_info,
                            formatAmount(
                                    context,
                                    booking.getRefundAmount(),
                                    unavailable
                            ),
                            formatAmount(
                                    context,
                                    booking.getCancellationCharge(),
                                    unavailable
                            )
                    )
            );
        } else {
            holder.tvRefundInfo.setVisibility(View.GONE);
        }
    }

    private void bindBookingStatus(
            TextView view,
            String status,
            Context context
    ) {
        String normalized = safeText(status, "").toUpperCase(Locale.ROOT);
        int colorRes;
        switch (normalized) {
            case "CONFIRMED":
            case "COMPLETED":
                colorRes = R.color.ev_success;
                break;
            case "PENDING":
                colorRes = R.color.ev_warning;
                break;
            case "CANCELLED":
            case "EXPIRED":
                colorRes = R.color.ev_error;
                break;
            default:
                colorRes = R.color.ev_text_secondary;
                break;
        }
        view.setText(
                normalized.isEmpty()
                        ? context.getString(R.string.booking_status_unknown)
                        : normalized
        );
        view.setTextColor(ContextCompat.getColor(context, colorRes));
    }

    private void bindBookingTime(
            OwnerBookingViewHolder holder,
            BookingHistoryResponse booking,
            String fallback
    ) {
        if (booking.getStartTime() == null || booking.getEndTime() == null) {
            holder.tvDate.setText(fallback);
            holder.tvTime.setText(fallback);
            return;
        }

        try {
            LocalDateTime start = LocalDateTime.parse(booking.getStartTime());
            LocalDateTime end = LocalDateTime.parse(booking.getEndTime());
            holder.tvDate.setText(start.format(DATE_FORMAT));

            if (start.toLocalDate().equals(end.toLocalDate())) {
                holder.tvTime.setText(
                        start.format(TIME_FORMAT)
                                + " - "
                                + end.format(TIME_FORMAT)
                );
            } else {
                holder.tvTime.setText(
                        start.format(TIME_FORMAT)
                                + " - "
                                + end.format(DATE_FORMAT)
                                + ", "
                                + end.format(TIME_FORMAT)
                );
            }
        } catch (DateTimeParseException ex) {
            holder.tvDate.setText(fallback);
            holder.tvTime.setText(fallback);
        }
    }

    private String formatAmount(
            Context context,
            BigDecimal amount,
            String fallback
    ) {
        if (amount == null) {
            return fallback;
        }
        return context.getString(
                R.string.my_booking_currency_format,
                amount.setScale(2, RoundingMode.HALF_UP).toPlainString()
        );
    }

    private String safeText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    @Override
    public int getItemCount() {
        return bookings.size();
    }

    static class OwnerBookingViewHolder extends RecyclerView.ViewHolder {

        final TextView tvBookingId;
        final TextView tvBookingStatus;
        final TextView tvChargerConnector;
        final TextView tvDate;
        final TextView tvTime;
        final TextView tvPaymentStatus;
        final TextView tvEstimated;
        final TextView tvAdvance;
        final TextView tvRefundInfo;

        OwnerBookingViewHolder(@NonNull View itemView) {
            super(itemView);
            tvBookingId = itemView.findViewById(R.id.tvOwnerBookingId);
            tvBookingStatus = itemView.findViewById(R.id.tvOwnerBookingStatus);
            tvChargerConnector =
                    itemView.findViewById(R.id.tvOwnerBookingChargerConnector);
            tvDate = itemView.findViewById(R.id.tvOwnerBookingDate);
            tvTime = itemView.findViewById(R.id.tvOwnerBookingTime);
            tvPaymentStatus =
                    itemView.findViewById(R.id.tvOwnerBookingPaymentStatus);
            tvEstimated = itemView.findViewById(R.id.tvOwnerBookingEstimated);
            tvAdvance = itemView.findViewById(R.id.tvOwnerBookingAdvance);
            tvRefundInfo = itemView.findViewById(R.id.tvOwnerBookingRefundInfo);
        }
    }
}
