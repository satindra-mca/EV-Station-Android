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
import com.google.android.material.button.MaterialButton;

import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Displays booking history records returned by the backend.
 */
public class BookingAdapter
        extends RecyclerView.Adapter<BookingAdapter.BookingViewHolder> {

    private final List<BookingHistoryResponse> bookingList =
            new ArrayList<>();

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern(
                    "dd MMM yyyy", Locale.ENGLISH
            );

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern(
                    "hh:mm a", Locale.ENGLISH
            );

    public interface OnBookingClickListener {

        void onBookingClick(BookingHistoryResponse booking);
    }

    private OnBookingClickListener bookingClickListener;

    public void setOnBookingClickListener(
            OnBookingClickListener listener) {

        this.bookingClickListener = listener;
    }

    /**
     * Replaces the displayed booking records.
     * Must be called on the main UI thread.
     */
    public void setBookings(
            List<BookingHistoryResponse> bookings) {

        bookingList.clear();

        if (bookings != null) {

            for (BookingHistoryResponse booking : bookings) {

                if (booking != null) {
                    bookingList.add(booking);
                }
            }
        }

        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public BookingViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType) {

        View view = LayoutInflater
                .from(parent.getContext())
                .inflate(
                        R.layout.item_booking,
                        parent,
                        false
                );

        return new BookingViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull BookingViewHolder holder,
            int position) {

        BookingHistoryResponse booking =
                bookingList.get(position);

        Context context = holder.itemView.getContext();

        String unavailable = context.getString(
                R.string.booking_value_unavailable
        );

        // Booking ID
        holder.tvBookingId.setText(
                booking.getBookingId() != null
                        ? context.getString(
                        R.string.booking_id_label,
                        booking.getBookingId()
                )
                        : unavailable
        );

        // Station information
        holder.tvBookingStationName.setText(
                getDisplayValue(
                        booking.getCpoName(),
                        context.getString(
                                R.string.booking_station_unknown
                        )
                )
        );

        holder.tvBookingLocation.setText(
                buildLocation(booking, unavailable)
        );

        // Booking status
        bindBookingStatus(
                holder,
                booking.getStatus(),
                context
        );

        // Booking date and time
        bindBookingTime(
                holder,
                booking,
                unavailable
        );

        // Advance amount
        if (booking.getAdvanceAmount() != null) {

            holder.tvBookingAdvanceAmount.setText(
                    context.getString(
                            R.string.my_booking_currency_format,
                            booking.getAdvanceAmount()
                                    .setScale(
                                            2,
                                            RoundingMode.HALF_UP
                                    )
                                    .toPlainString()
                    )
            );

        } else {

            holder.tvBookingAdvanceAmount.setText(
                    unavailable
            );
        }

        // Enable details navigation only for valid IDs.
        boolean validBooking =
                booking.getBookingId() != null
                        && booking.getBookingId() > 0;

        holder.btnBookingDetails.setEnabled(
                validBooking && bookingClickListener != null
        );

        holder.btnBookingDetails.setOnClickListener(view -> {

            int currentPosition =
                    holder.getBindingAdapterPosition();

            if (currentPosition == RecyclerView.NO_POSITION) {
                return;
            }

            BookingHistoryResponse selectedBooking =
                    bookingList.get(currentPosition);

            if (bookingClickListener != null
                    && selectedBooking.getBookingId() != null
                    && selectedBooking.getBookingId() > 0) {

                bookingClickListener.onBookingClick(
                        selectedBooking
                );
            }
        });
    }

    @Override
    public int getItemCount() {

        return bookingList.size();
    }

    /**
     * Returns a readable value for nullable fields.
     */
    private String getDisplayValue(
            String value,
            String fallback) {

        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }

        return value.trim();
    }

    /**
     * Combines station address and city information.
     */
    private String buildLocation(
            BookingHistoryResponse booking,
            String fallback) {

        String location = getDisplayValue(
                booking.getLocation(), ""
        );

        String city = getDisplayValue(
                booking.getCityVillage(), ""
        );

        if (location.isEmpty()) {
            return city.isEmpty() ? fallback : city;
        }

        if (city.isEmpty()
                || location.toLowerCase(Locale.ROOT)
                .contains(city.toLowerCase(Locale.ROOT))) {

            return location;
        }

        return location + ", " + city;
    }

    /**
     * Displays the booking status using existing theme colors.
     */
    private void bindBookingStatus(
            BookingViewHolder holder,
            String status,
            Context context) {

        String normalizedStatus = getDisplayValue(
                status, ""
        ).toUpperCase(Locale.ROOT);

        int colorResource;

        switch (normalizedStatus) {

            case "CONFIRMED":
            case "COMPLETED":

                colorResource = R.color.ev_success;
                break;

            case "PENDING":

                colorResource = R.color.ev_warning;
                break;

            case "CANCELLED":
            case "EXPIRED":

                colorResource = R.color.ev_error;
                break;

            default:

                colorResource = R.color.ev_text_secondary;
                break;
        }

        holder.tvBookingStatus.setText(
                normalizedStatus.isEmpty()
                        ? context.getString(
                        R.string.booking_status_unknown
                )
                        : normalizedStatus
        );

        holder.tvBookingStatus.setTextColor(
                ContextCompat.getColor(
                        context,
                        colorResource
                )
        );
    }

    /**
     * Formats backend ISO local date-time values.
     */
    private void bindBookingTime(
            BookingViewHolder holder,
            BookingHistoryResponse booking,
            String fallback) {

        if (booking.getStartTime() == null
                || booking.getEndTime() == null) {

            holder.tvBookingDate.setText(fallback);
            holder.tvBookingTime.setText(fallback);

            return;
        }

        try {

            LocalDateTime start =
                    LocalDateTime.parse(
                            booking.getStartTime()
                    );

            LocalDateTime end =
                    LocalDateTime.parse(
                            booking.getEndTime()
                    );

            holder.tvBookingDate.setText(
                    start.format(DATE_FORMAT)
            );

            String timeRange;

            if (start.toLocalDate().equals(end.toLocalDate())) {

                timeRange = start.format(TIME_FORMAT)
                        + " - "
                        + end.format(TIME_FORMAT);

            } else {

                timeRange = start.format(TIME_FORMAT)
                        + " - "
                        + end.format(DATE_FORMAT)
                        + ", "
                        + end.format(TIME_FORMAT);
            }

            holder.tvBookingTime.setText(timeRange);

        } catch (DateTimeParseException exception) {

            holder.tvBookingDate.setText(fallback);
            holder.tvBookingTime.setText(fallback);
        }
    }

    /**
     * Holds booking card view references.
     */
    static class BookingViewHolder
            extends RecyclerView.ViewHolder {

        final TextView tvBookingId;
        final TextView tvBookingStatus;
        final TextView tvBookingStationName;
        final TextView tvBookingLocation;
        final TextView tvBookingDate;
        final TextView tvBookingTime;
        final TextView tvBookingAdvanceAmount;

        final MaterialButton btnBookingDetails;

        BookingViewHolder(@NonNull View itemView) {

            super(itemView);

            tvBookingId = itemView.findViewById(
                    R.id.tvBookingId
            );

            tvBookingStatus = itemView.findViewById(
                    R.id.tvBookingStatus
            );

            tvBookingStationName = itemView.findViewById(
                    R.id.tvBookingStationName
            );

            tvBookingLocation = itemView.findViewById(
                    R.id.tvBookingLocation
            );

            tvBookingDate = itemView.findViewById(
                    R.id.tvBookingDate
            );

            tvBookingTime = itemView.findViewById(
                    R.id.tvBookingTime
            );

            tvBookingAdvanceAmount = itemView.findViewById(
                    R.id.tvBookingAdvanceAmount
            );

            btnBookingDetails = itemView.findViewById(
                    R.id.btnBookingDetails
            );
        }
    }
}
