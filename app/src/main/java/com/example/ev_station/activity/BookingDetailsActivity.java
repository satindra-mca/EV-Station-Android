
package com.example.ev_station.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.ev_station.R;
import com.example.ev_station.model.response.BookingHistoryResponse;
import com.example.ev_station.repository.BookingRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import androidx.appcompat.app.AlertDialog;

import com.example.ev_station.model.request.BookingCancellationRequest;
import com.example.ev_station.model.response.BookingResponse;
/**
 * Displays booking details retrieved from the backend
 * for the authenticated booking owner.
 */
public class BookingDetailsActivity extends AppCompatActivity {

    public static final String EXTRA_BOOKING_ID =
            "history_booking_id";

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern(
                    "dd MMM yyyy", Locale.ENGLISH
            );

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern(
                    "hh:mm a", Locale.ENGLISH
            );

    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern(
                    "dd MMM yyyy, hh:mm a", Locale.ENGLISH
            );

    private long bookingId;

    private ScrollView scrollBookingDetails;

    private LinearLayout layoutHistoryDetailsLoading;
    private LinearLayout layoutHistoryDetailsError;

    private TextView tvHistoryDetailsError;

    private MaterialButton btnHistoryDetailsRetry;
    private MaterialButton btnHistoryCancelBooking;

    private BookingRepository bookingRepository;
    private SessionManager sessionManager;

    private BookingHistoryResponse currentBooking;

    private Call<BookingHistoryResponse> bookingDetailsCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean navigatingToLogin = false;

    private Call<BookingResponse> cancellationCall;

    private boolean cancellationInProgress = false;

    /**
     * Creates an intent containing the selected booking ID.
     */
    public static Intent createIntent(
            Context context,
            long bookingId) {

        Intent intent = new Intent(
                context,
                BookingDetailsActivity.class
        );

        intent.putExtra(
                EXTRA_BOOKING_ID,
                bookingId
        );

        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_booking_details);

        bookingRepository = new BookingRepository(this);
        sessionManager = new SessionManager(this);

        bookingId = getIntent().getLongExtra(
                EXTRA_BOOKING_ID,
                -1L
        );

        initializeViews();
        setupListeners();

        if (bookingId <= 0) {

            showError(
                    R.string.history_detail_invalid_id,
                    false
            );

        } else {

            showLoading();
        }
    }

    @Override
    protected void onResume() {

        super.onResume();

        if (bookingId > 0
                && !requestInProgress
                && !navigatingToLogin) {

            validateSessionAndLoadDetails();
        }
    }

    /**
     * Initializes booking details views.
     */
    private void initializeViews() {

        scrollBookingDetails = findViewById(
                R.id.scrollBookingDetails
        );

        layoutHistoryDetailsLoading = findViewById(
                R.id.layoutHistoryDetailsLoading
        );

        layoutHistoryDetailsError = findViewById(
                R.id.layoutHistoryDetailsError
        );

        tvHistoryDetailsError = findViewById(
                R.id.tvHistoryDetailsError
        );

        btnHistoryDetailsRetry = findViewById(
                R.id.btnHistoryDetailsRetry
        );

        btnHistoryCancelBooking = findViewById(
                R.id.btnHistoryCancelBooking
        );

        // Cancellation will be integrated separately.
        btnHistoryCancelBooking.setVisibility(View.GONE);
    }

    private void setupListeners() {

        findViewById(R.id.ivBookingDetailsBack)
                .setOnClickListener(view -> finish());

        btnHistoryDetailsRetry.setOnClickListener(view -> {

            if (!requestInProgress
                    && !cancellationInProgress
                    && bookingId > 0) {

                validateSessionAndLoadDetails();
            }
        });

        btnHistoryCancelBooking.setOnClickListener(
                view -> showCancellationDialog()
        );
    }

    /**
     * Validates the encrypted session before loading details.
     */
    private void validateSessionAndLoadDetails() {

        if (!isActivityAvailable()
                || requestInProgress
                || cancellationInProgress) {

            return;
        }
        requestInProgress = true;

        showLoading();

        sessionExecutor.execute(() -> {

            boolean loggedIn =
                    sessionManager.isLoggedIn();

            String role = loggedIn
                    ? sessionManager.getRole()
                    : null;

            runOnUiThread(() -> {

                if (!isActivityAvailable()) {
                    return;
                }

                requestInProgress = false;

                if (!loggedIn || role == null) {

                    navigateToLogin();
                    return;
                }

                if (!"USER".equals(role)) {

                    showError(
                            R.string.booking_access_denied,
                            false
                    );

                    return;
                }

                fetchBookingDetails();
            });
        });
    }

    /**
     * Retrieves fresh booking details asynchronously.
     */
    private void fetchBookingDetails() {

        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        cancelDetailsRequest();

        requestInProgress = true;

        showLoading();

        bookingDetailsCall =
                bookingRepository.getBookingById(bookingId);

        bookingDetailsCall.enqueue(
                new Callback<BookingHistoryResponse>() {

                    @Override
                    public void onResponse(
                            @NonNull Call<BookingHistoryResponse> call,
                            @NonNull Response<BookingHistoryResponse> response) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != bookingDetailsCall) {

                            return;
                        }

                        bookingDetailsCall = null;
                        requestInProgress = false;

                        if (response.isSuccessful()) {

                            handleSuccessfulResponse(
                                    response.body()
                            );

                        } else {

                            handleHttpError(response.code());
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<BookingHistoryResponse> call,
                            @NonNull Throwable throwable) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != bookingDetailsCall) {

                            return;
                        }

                        bookingDetailsCall = null;
                        requestInProgress = false;

                        showError(
                                throwable instanceof IOException
                                        ? R.string.booking_network_error
                                        : R.string.api_unexpected_error,
                                true
                        );
                    }
                });
    }

    /**
     * Validates the returned booking before displaying it.
     */
    private void handleSuccessfulResponse(
            BookingHistoryResponse booking) {

        if (booking == null
                || booking.getBookingId() == null
                || booking.getBookingId() != bookingId) {

            showError(
                    R.string.history_detail_invalid_response,
                    true
            );

            return;
        }

        currentBooking = booking;

        bindBookingDetails(booking);

        showContent();
    }

    /**
     * Displays server-provided booking information.
     */
    private void bindBookingDetails(
            BookingHistoryResponse booking) {

        setText(
                R.id.tvHistoryBookingId,
                getString(
                        R.string.booking_id_label,
                        booking.getBookingId()
                )
        );

        bindStatus(
                R.id.tvHistoryBookingStatus,
                R.string.history_detail_status,
                booking.getStatus()
        );

        setText(
                R.id.tvHistoryStationName,
                displayValue(booking.getCpoName())
        );

        setText(
                R.id.tvHistoryStationLocation,
                buildLocation(booking)
        );

        setText(
                R.id.tvHistoryCharger,
                getString(
                        R.string.history_detail_charger,
                        displayValue(booking.getChargerType())
                )
        );

        setText(
                R.id.tvHistoryConnector,
                booking.getConnectorNumber() != null
                        ? getString(
                        R.string.history_detail_connector,
                        booking.getConnectorNumber()
                )
                        : getString(
                        R.string.booking_value_unavailable
                )
        );

        bindBookingSchedule(booking);

        bindPaymentDetails(booking);

        updateCancellationButton(booking);

    }

    /**
     * Determines whether the cancellation action should
     * be available based on the current booking details.
     *
     * The backend performs final eligibility validation.
     */
    private boolean canCancelBooking(
            BookingHistoryResponse booking) {

        if (booking == null
                || booking.getStatus() == null
                || booking.getStartTime() == null) {

            return false;
        }

        String status = booking.getStatus()
                .trim()
                .toUpperCase(Locale.ROOT);

        if (!"PENDING".equals(status)
                && !"CONFIRMED".equals(status)) {

            return false;
        }

        try {

            LocalDateTime startTime =
                    LocalDateTime.parse(
                            booking.getStartTime()
                    );

            return startTime.isAfter(
                    LocalDateTime.now()
            );

        } catch (DateTimeParseException exception) {

            return false;
        }
    }

    /**
     * Updates cancellation button visibility and state.
     */
    private void updateCancellationButton(
            BookingHistoryResponse booking) {

        boolean eligible = canCancelBooking(booking);

        btnHistoryCancelBooking.setVisibility(
                eligible ? View.VISIBLE : View.GONE
        );

        btnHistoryCancelBooking.setEnabled(
                eligible
                        && !requestInProgress
                        && !cancellationInProgress
        );
    }

    /**
     * Requests confirmation before cancelling a booking.
     */
    private void showCancellationDialog() {

        if (!isActivityAvailable()
                || requestInProgress
                || cancellationInProgress
                || !canCancelBooking(currentBooking)) {

            return;
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.history_cancel_title)
                .setMessage(R.string.history_cancel_message)
                .setNegativeButton(
                        R.string.history_cancel_keep,
                        (dialog, which) -> dialog.dismiss()
                )
                .setPositiveButton(
                        R.string.history_cancel_confirm,
                        (dialog, which) -> cancelBooking()
                )
                .show();
    }

    /**
     * Sends a cancellation request to the backend.
     *
     * Cancellation charges and refunds are calculated
     * exclusively by the backend.
     */
    private void cancelBooking() {

        if (!isActivityAvailable()
                || requestInProgress
                || cancellationInProgress
                || !canCancelBooking(currentBooking)) {

            return;
        }

        cancellationInProgress = true;

        btnHistoryCancelBooking.setEnabled(false);

        btnHistoryCancelBooking.setText(
                R.string.history_cancel_processing
        );

        BookingCancellationRequest request =
                new BookingCancellationRequest(
                        "User requested cancellation"
                );

        cancellationCall =
                bookingRepository.cancelBooking(
                        bookingId,
                        request
                );

        cancellationCall.enqueue(
                new Callback<BookingResponse>() {

                    @Override
                    public void onResponse(
                            @NonNull Call<BookingResponse> call,
                            @NonNull Response<BookingResponse> response) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != cancellationCall) {

                            return;
                        }

                        finishCancellationRequest();

                        if (response.isSuccessful()) {

                            handleCancellationSuccess(
                                    response.body()
                            );

                        } else if (response.code() == 401) {

                            handleUnauthorized();

                        } else if (response.code() == 403
                                || response.code() == 404) {

                            handleHttpError(response.code());

                        } else {

                            showCancellationFailure(
                                    R.string.history_cancel_failed
                            );
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<BookingResponse> call,
                            @NonNull Throwable throwable) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != cancellationCall) {

                            return;
                        }

                        finishCancellationRequest();

                        // The server may have processed the request
                        // even when the response was not received.
                        showCancellationFailure(
                                R.string.history_cancel_uncertain
                        );
                    }
                });
    }

    /**
     * Restores the cancellation button after a request.
     */
    private void finishCancellationRequest() {

        cancellationCall = null;

        cancellationInProgress = false;

        btnHistoryCancelBooking.setText(
                R.string.history_detail_cancel_action
        );

        btnHistoryCancelBooking.setEnabled(false);
    }

    /**
     * Displays server-provided cancellation results.
     */
    private void handleCancellationSuccess(
            BookingResponse booking) {

        if (booking == null
                || booking.getId() == null
                || booking.getId() != bookingId
                || !"CANCELLED".equalsIgnoreCase(
                booking.getStatus()
        )) {

            showCancellationFailure(
                    R.string.history_cancel_uncertain
            );

            return;
        }

        btnHistoryCancelBooking.setVisibility(View.GONE);

        String message = getString(
                R.string.history_cancel_result_message,
                formatCurrency(
                        booking.getCancellationCharge()
                ),
                formatCurrency(
                        booking.getRefundAmount()
                )
        );

        // Refresh booking details using the authoritative
        // booking history endpoint.
        validateSessionAndLoadDetails();

        new AlertDialog.Builder(this)
                .setTitle(
                        R.string.history_cancel_result_title
                )
                .setMessage(message)
                .setPositiveButton(
                        android.R.string.ok,
                        (dialog, which) -> dialog.dismiss()
                )
                .show();
    }

    /**
     * Refreshes booking details after a failed or
     * uncertain cancellation result.
     */
    private void showCancellationFailure(
            int messageResource) {

        android.widget.Toast.makeText(
                this,
                messageResource,
                android.widget.Toast.LENGTH_LONG
        ).show();

        validateSessionAndLoadDetails();
    }

    /**
     * Displays the booking date once for same-day bookings.
     * Includes the end date when the booking crosses midnight.
     */
    private void bindBookingSchedule(
            BookingHistoryResponse booking) {

        String unavailable = getString(
                R.string.booking_value_unavailable
        );

        String bookingDate = unavailable;
        String startTime = unavailable;
        String endTime = unavailable;

        try {

            if (booking.getStartTime() != null
                    && booking.getEndTime() != null) {

                LocalDateTime start = LocalDateTime.parse(
                        booking.getStartTime()
                );

                LocalDateTime end = LocalDateTime.parse(
                        booking.getEndTime()
                );

                bookingDate = start.format(DATE_FORMAT);

                startTime = start.format(TIME_FORMAT);

                if (start.toLocalDate().equals(end.toLocalDate())) {

                    endTime = end.format(TIME_FORMAT);

                } else {

                    endTime = end.format(DATE_TIME_FORMAT);
                }
            }

        } catch (DateTimeParseException exception) {

            bookingDate = unavailable;
            startTime = unavailable;
            endTime = unavailable;
        }

        setText(
                R.id.tvHistoryBookingDate,
                getString(
                        R.string.history_detail_date,
                        bookingDate
                )
        );

        setText(
                R.id.tvHistoryStartTime,
                getString(
                        R.string.history_detail_start,
                        startTime
                )
        );

        setText(
                R.id.tvHistoryEndTime,
                getString(
                        R.string.history_detail_end,
                        endTime
                )
        );

        setText(
                R.id.tvHistoryCreatedAt,
                getString(
                        R.string.history_detail_created,
                        formatDateTime(booking.getCreatedAt())
                )
        );

        TextView cancelledAt = findViewById(
                R.id.tvHistoryCancelledAt
        );

        if (booking.getCancelledAt() != null
                && !booking.getCancelledAt().trim().isEmpty()) {

            cancelledAt.setText(
                    getString(
                            R.string.history_detail_cancelled,
                            formatDateTime(booking.getCancelledAt())
                    )
            );

            cancelledAt.setVisibility(View.VISIBLE);

        } else {

            cancelledAt.setVisibility(View.GONE);
        }
    }

    /**
     * Displays payment amounts without recalculating
     * cancellation charges or refunds on the client.
     */
    private void bindPaymentDetails(
            BookingHistoryResponse booking) {

        setText(
                R.id.tvHistoryEstimated,
                getString(
                        R.string.history_detail_estimated,
                        formatCurrency(booking.getEstimatedAmount())
                )
        );

        setText(
                R.id.tvHistoryAdvance,
                getString(
                        R.string.history_detail_advance,
                        formatCurrency(booking.getAdvanceAmount())
                )
        );

        setText(
                R.id.tvHistoryFinalAmount,
                getString(
                        R.string.history_detail_final,
                        formatCurrency(booking.getFinalAmount())
                )
        );

        setText(
                R.id.tvHistoryCancellationCharge,
                getString(
                        R.string.history_detail_charge,
                        formatCurrency(booking.getCancellationCharge())
                )
        );

        setText(
                R.id.tvHistoryRefundAmount,
                getString(
                        R.string.history_detail_refund,
                        formatCurrency(booking.getRefundAmount())
                )
        );

        bindStatus(
                R.id.tvHistoryPaymentStatus,
                R.string.history_detail_payment_status,
                booking.getPaymentStatus()
        );
    }

    private void bindStatus(
            int viewId,
            int formatResource,
            String status) {

        TextView textView = findViewById(viewId);

        String normalizedStatus = status == null
                ? ""
                : status.trim().toUpperCase(Locale.ROOT);

        int colorResource;

        switch (normalizedStatus) {

            case "CONFIRMED":
            case "COMPLETED":
            case "PAID":
            case "REFUNDED":

                colorResource = R.color.ev_success;
                break;

            case "PENDING":
            case "PARTIALLY_REFUNDED":

                colorResource = R.color.ev_warning;
                break;

            case "CANCELLED":
            case "EXPIRED":
            case "FAILED":

                colorResource = R.color.ev_error;
                break;

            default:

                colorResource = R.color.ev_text_secondary;
                break;
        }

        textView.setText(
                getString(
                        formatResource,
                        normalizedStatus.isEmpty()
                                ? getString(
                                R.string.booking_status_unknown
                        )
                                : normalizedStatus
                )
        );

        textView.setTextColor(
                ContextCompat.getColor(this, colorResource)
        );
    }

    private String buildLocation(
            BookingHistoryResponse booking) {

        String location = booking.getLocation() == null
                ? ""
                : booking.getLocation().trim();

        String city = booking.getCityVillage() == null
                ? ""
                : booking.getCityVillage().trim();

        if (location.isEmpty()) {
            return displayValue(city);
        }

        if (city.isEmpty()
                || location.toLowerCase(Locale.ROOT)
                .contains(city.toLowerCase(Locale.ROOT))) {

            return location;
        }

        return location + ", " + city;
    }

    private String displayValue(String value) {

        if (value == null || value.trim().isEmpty()) {

            return getString(
                    R.string.booking_value_unavailable
            );
        }

        return value.trim();
    }

    private String formatCurrency(BigDecimal amount) {

        if (amount == null) {

            return getString(
                    R.string.booking_value_unavailable
            );
        }

        return getString(
                R.string.my_booking_currency_format,
                amount.setScale(
                        2,
                        RoundingMode.HALF_UP
                ).toPlainString()
        );
    }

    private String formatDateTime(String value) {

        if (value != null) {

            try {

                return LocalDateTime.parse(value)
                        .format(DATE_TIME_FORMAT);

            } catch (DateTimeParseException ignored) {
                // Display fallback for malformed timestamps.
            }
        }

        return getString(
                R.string.booking_value_unavailable
        );
    }

    private void setText(int viewId, String value) {

        TextView textView = findViewById(viewId);
        textView.setText(value);
    }

    /**
     * Handles backend HTTP errors.
     */
    private void handleHttpError(int statusCode) {

        if (statusCode == 401) {

            handleUnauthorized();

        } else if (statusCode == 403) {

            showError(
                    R.string.booking_access_denied,
                    false
            );

        } else if (statusCode == 404) {

            showError(
                    R.string.history_detail_not_found,
                    false
            );

        } else {

            showError(
                    R.string.history_detail_error,
                    true
            );
        }
    }

    /**
     * Rechecks the session after an unauthorized response.
     */
    private void handleUnauthorized() {

        requestInProgress = true;

        sessionExecutor.execute(() -> {

            boolean loggedIn =
                    sessionManager.isLoggedIn();

            String role = loggedIn
                    ? sessionManager.getRole()
                    : null;

            runOnUiThread(() -> {

                if (!isActivityAvailable()) {
                    return;
                }

                requestInProgress = false;

                if (!loggedIn || role == null) {

                    navigateToLogin();

                } else if (!"USER".equals(role)) {

                    showError(
                            R.string.booking_access_denied,
                            false
                    );

                } else {

                    showError(
                            R.string.station_unauthorized,
                            true
                    );
                }
            });
        });
    }

    private void showLoading() {

        currentBooking = null;

        scrollBookingDetails.setVisibility(View.GONE);

        layoutHistoryDetailsError.setVisibility(View.GONE);

        layoutHistoryDetailsLoading.setVisibility(View.VISIBLE);
    }

    private void showContent() {

        layoutHistoryDetailsLoading.setVisibility(View.GONE);

        layoutHistoryDetailsError.setVisibility(View.GONE);

        scrollBookingDetails.setVisibility(View.VISIBLE);
    }

    private void showError(
            int messageResource,
            boolean showRetry) {

        currentBooking = null;

        scrollBookingDetails.setVisibility(View.GONE);

        layoutHistoryDetailsLoading.setVisibility(View.GONE);

        layoutHistoryDetailsError.setVisibility(View.VISIBLE);

        tvHistoryDetailsError.setText(messageResource);

        btnHistoryDetailsRetry.setVisibility(
                showRetry ? View.VISIBLE : View.GONE
        );
    }

    private void navigateToLogin() {

        if (!isActivityAvailable()) {
            return;
        }

        navigatingToLogin = true;

        currentBooking = null;

        cancelDetailsRequest();

        SessionNavigator.navigateToLogin(this);
    }

    private boolean isActivityAvailable() {

        return !isFinishing()
                && !isDestroyed()
                && !navigatingToLogin;
    }

    private void cancelDetailsRequest() {

        if (bookingDetailsCall != null) {

            bookingDetailsCall.cancel();

            bookingDetailsCall = null;
        }
    }

    @Override
    protected void onDestroy() {

        cancelDetailsRequest();

        if (cancellationCall != null) {

            cancellationCall.cancel();

            cancellationCall = null;
        }

        sessionExecutor.shutdownNow();

        super.onDestroy();
    }
}
