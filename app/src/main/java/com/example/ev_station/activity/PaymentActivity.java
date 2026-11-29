package com.example.ev_station.activity;

import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.example.ev_station.R;
import com.example.ev_station.model.request.PaymentRequest;
import com.example.ev_station.model.response.BookingResponse;
import com.example.ev_station.repository.BookingRepository;
import com.google.android.material.button.MaterialButton;

import java.math.BigDecimal;
import java.math.RoundingMode;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import android.content.Intent;
import androidx.activity.OnBackPressedCallback;
/**
 * Displays booking payment details and confirms
 * simulated advance payments through the backend.
 */
public class PaymentActivity extends AppCompatActivity {

    // Intent extra keys
    public static final String EXTRA_BOOKING_ID =
            "payment_booking_id";

    public static final String EXTRA_START_TIME =
            "payment_start_time";

    public static final String EXTRA_END_TIME =
            "payment_end_time";

    public static final String EXTRA_ESTIMATED_AMOUNT =
            "payment_estimated_amount";

    public static final String EXTRA_ADVANCE_AMOUNT =
            "payment_advance_amount";

    public static final String EXTRA_PAYMENT_EXPIRY =
            "payment_expiry";

    // Booking data
    private long bookingId;
    private String startTime;
    private String endTime;
    private String paymentExpiry;

    private BigDecimal estimatedAmount;
    private BigDecimal advanceAmount;

    // UI components
    private TextView tvPaymentBookingId;
    private TextView tvPaymentSlot;
    private TextView tvPaymentEstimated;
    private TextView tvPaymentAdvance;
    private TextView tvPaymentRemaining;
    private TextView tvPaymentPayable;
    private TextView tvPaymentExpiry;
    private TextView tvPaymentMessage;

    private ProgressBar pbPayment;
    private MaterialButton btnConfirmPayment;

    // Repository and request state
    private BookingRepository bookingRepository;
    private Call<BookingResponse> paymentCall;

    private boolean paymentLoading = false;
    private boolean paymentCompleted = false;
    private boolean paymentBlocked = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_payment);

        initializeViews();

        bookingRepository = new BookingRepository(this);

        if (!readBookingDetails()) {

            Toast.makeText(
                    this,
                    R.string.payment_invalid_booking,
                    Toast.LENGTH_LONG
            ).show();

            finish();
            return;
        }

        displayBookingDetails();

        btnConfirmPayment.setEnabled(true);

        btnConfirmPayment.setOnClickListener(
                view -> confirmPayment()
        );

        findViewById(R.id.ivPaymentBack)
                .setOnClickListener(view -> handleBackNavigation());

        // Handle system back navigation.
        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        handleBackNavigation();
                    }
                }
        );

    }

    /**
     * Initializes payment screen views.
     */
    private void initializeViews() {

        tvPaymentBookingId =
                findViewById(R.id.tvPaymentBookingId);

        tvPaymentSlot =
                findViewById(R.id.tvPaymentSlot);

        tvPaymentEstimated =
                findViewById(R.id.tvPaymentEstimated);

        tvPaymentAdvance =
                findViewById(R.id.tvPaymentAdvance);

        tvPaymentRemaining =
                findViewById(R.id.tvPaymentRemaining);

        tvPaymentPayable =
                findViewById(R.id.tvPaymentPayable);

        tvPaymentExpiry =
                findViewById(R.id.tvPaymentExpiry);

        tvPaymentMessage =
                findViewById(R.id.tvPaymentMessage);

        pbPayment =
                findViewById(R.id.pbPayment);

        btnConfirmPayment =
                findViewById(R.id.btnConfirmPayment);
    }

    /**
     * Reads and validates booking details received
     * from the slot booking screen.
     */
    private boolean readBookingDetails() {

        bookingId = getIntent().getLongExtra(
                EXTRA_BOOKING_ID, -1L
        );

        startTime = getIntent().getStringExtra(
                EXTRA_START_TIME
        );

        endTime = getIntent().getStringExtra(
                EXTRA_END_TIME
        );

        paymentExpiry = getIntent().getStringExtra(
                EXTRA_PAYMENT_EXPIRY
        );

        String estimatedValue = getIntent().getStringExtra(
                EXTRA_ESTIMATED_AMOUNT
        );

        String advanceValue = getIntent().getStringExtra(
                EXTRA_ADVANCE_AMOUNT
        );

        if (bookingId <= 0
                || isBlank(startTime)
                || isBlank(endTime)
                || isBlank(paymentExpiry)
                || isBlank(estimatedValue)
                || isBlank(advanceValue)) {

            return false;
        }

        try {

            estimatedAmount = new BigDecimal(estimatedValue);
            advanceAmount = new BigDecimal(advanceValue);

        } catch (NumberFormatException exception) {

            return false;
        }

        return estimatedAmount.signum() > 0
                && advanceAmount.signum() > 0
                && advanceAmount.compareTo(estimatedAmount) <= 0;
    }

    /**
     * Displays booking details and server-calculated amounts.
     */
    private void displayBookingDetails() {

        tvPaymentBookingId.setText(
                getString(
                        R.string.payment_booking_id,
                        bookingId
                )
        );

        tvPaymentSlot.setText(
                formatDateTime(startTime)
                        + "\n"
                        + formatDateTime(endTime)
        );

        tvPaymentEstimated.setText(
                formatCurrency(estimatedAmount)
        );

        tvPaymentAdvance.setText(
                formatCurrency(advanceAmount)
        );

        BigDecimal remainingAmount =
                estimatedAmount.subtract(advanceAmount);

        tvPaymentRemaining.setText(
                formatCurrency(remainingAmount)
        );

        tvPaymentPayable.setText(
                formatCurrency(advanceAmount)
        );

        tvPaymentExpiry.setText(
                getString(
                        R.string.payment_expiry,
                        formatDateTime(paymentExpiry)
                )
        );
    }

    /**
     * Submits the exact advance amount returned
     * by the backend during booking creation.
     */
    private void confirmPayment() {

        if (paymentLoading
                || paymentCompleted
                || paymentBlocked
                || !isActivityAvailable()) {

            return;
        }

        setPaymentLoading(true);

        showMessage(
                getString(R.string.payment_processing),
                false
        );

        PaymentRequest request =
                new PaymentRequest(advanceAmount);

        paymentCall = bookingRepository.confirmPayment(
                bookingId,
                request
        );

        paymentCall.enqueue(new Callback<BookingResponse>() {

            @Override
            public void onResponse(
                    Call<BookingResponse> call,
                    Response<BookingResponse> response
            ) {

                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != paymentCall) {

                    return;
                }

                paymentCall = null;

                if (!response.isSuccessful()) {

                    handlePaymentHttpError(response.code());
                    return;
                }

                BookingResponse booking = response.body();

                if (booking == null
                        || booking.getId() == null
                        || booking.getId().longValue() != bookingId
                        || !"CONFIRMED".equals(booking.getStatus())
                        || !"PAID".equals(booking.getPaymentStatus())
                        || booking.getAdvanceAmount() == null
                        || booking.getAdvanceAmount()
                        .compareTo(advanceAmount) != 0
                        || isBlank(booking.getStartTime())
                        || isBlank(booking.getEndTime())
                        || booking.getEstimatedAmount() == null
                        || booking.getEstimatedAmount()
                        .compareTo(estimatedAmount) != 0) {

                    setPaymentLoading(false);

                    showMessage(
                            getString(R.string.payment_uncertain),
                            true
                    );

                    return;
                }
                paymentCompleted = true;

                setPaymentLoading(false);

                showMessage(
                        getString(R.string.payment_success),
                        false
                );

                tvPaymentExpiry.setVisibility(View.GONE);

                navigateToConfirmation(booking);
            }

            @Override
            public void onFailure(
                    Call<BookingResponse> call,
                    Throwable throwable
            ) {

                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != paymentCall) {

                    return;
                }

                paymentCall = null;

                setPaymentLoading(false);

                showMessage(
                        getString(R.string.payment_uncertain),
                        true
                );
            }
        });
    }

    /**
     * Handles unsuccessful payment API responses.
     */
    private void handlePaymentHttpError(int statusCode) {

        int messageResource;

        switch (statusCode) {

            case 400:
            case 409:

                paymentBlocked = true;
                messageResource = R.string.payment_rejected;
                break;

            case 401:

                paymentBlocked = true;
                messageResource = R.string.payment_unauthorized;
                break;

            case 403:

                paymentBlocked = true;
                messageResource = R.string.payment_forbidden;
                break;

            case 404:

                paymentBlocked = true;
                messageResource = R.string.payment_booking_not_found;
                break;

            default:

                messageResource = R.string.payment_uncertain;
                break;
        }

        setPaymentLoading(false);

        showMessage(
                getString(messageResource),
                true
        );
    }

    /**
     * Updates loading state and prevents duplicate submissions.
     */
    private void setPaymentLoading(boolean loading) {

        paymentLoading = loading;

        pbPayment.setVisibility(
                loading ? View.VISIBLE : View.GONE
        );

        btnConfirmPayment.setEnabled(
                !loading
                        && !paymentCompleted
                        && !paymentBlocked
        );

        btnConfirmPayment.setText(
                loading
                        ? R.string.payment_processing
                        : R.string.payment_confirm
        );
    }

    /**
     * Displays payment status or error feedback.
     */
    private void showMessage(String message, boolean error) {

        tvPaymentMessage.setVisibility(View.VISIBLE);
        tvPaymentMessage.setText(message);

        tvPaymentMessage.setTextColor(
                ContextCompat.getColor(
                        this,
                        error
                                ? android.R.color.holo_red_dark
                                : R.color.ev_primary
                )
        );
    }

    /**
     * Opens the confirmation screen using the verified
     * successful payment response.
     */
    private void navigateToConfirmation(BookingResponse booking) {

        Intent intent = new Intent(
                this,
                BookingConfirmationActivity.class
        );

        intent.putExtra(
                EXTRA_BOOKING_ID,
                booking.getId().longValue()
        );

        intent.putExtra(
                EXTRA_START_TIME,
                booking.getStartTime()
        );

        intent.putExtra(
                EXTRA_END_TIME,
                booking.getEndTime()
        );

        intent.putExtra(
                EXTRA_ESTIMATED_AMOUNT,
                booking.getEstimatedAmount().toPlainString()
        );

        intent.putExtra(
                EXTRA_ADVANCE_AMOUNT,
                booking.getAdvanceAmount().toPlainString()
        );

        startActivity(intent);
        finish();
    }

    /**
     * Handles navigation away from a pending payment.
     */
    private void handleBackNavigation() {

        if (paymentLoading) {

            Toast.makeText(
                    this,
                    R.string.payment_processing,
                    Toast.LENGTH_SHORT
            ).show();

            return;
        }

        if (paymentCompleted) {

            finish();
            return;
        }

        new AlertDialog.Builder(this)
                .setTitle(R.string.payment_leave_title)
                .setMessage(R.string.payment_leave_message)
                .setNegativeButton(
                        android.R.string.cancel,
                        (dialog, which) -> dialog.dismiss()
                )
                .setPositiveButton(
                        R.string.payment_leave,
                        (dialog, which) -> finish()
                )
                .show();
    }

    private String formatCurrency(BigDecimal amount) {

        return getString(
                R.string.payment_currency,
                amount.setScale(
                        2,
                        RoundingMode.HALF_UP
                ).toPlainString()
        );
    }

    private String formatDateTime(String value) {

        return value.replace('T', ' ');
    }

    private boolean isBlank(String value) {

        return value == null || value.trim().isEmpty();
    }

    private boolean isActivityAvailable() {

        return !isFinishing() && !isDestroyed();
    }

    @Override
    protected void onDestroy() {

        if (paymentCall != null) {

            paymentCall.cancel();
            paymentCall = null;
        }

        super.onDestroy();
    }
}