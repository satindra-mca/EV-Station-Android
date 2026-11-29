package com.example.ev_station.activity;

import android.content.Intent;
import android.os.Bundle;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.example.ev_station.R;

import java.math.BigDecimal;
import java.math.RoundingMode;

import androidx.activity.OnBackPressedCallback;

/**
 * Displays confirmed booking details after a successful
 * simulated advance payment.
 */
public class BookingConfirmationActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(
                R.layout.activity_booking_confirmation
        );

        if (!displayConfirmationDetails()) {

            Toast.makeText(
                    this,
                    R.string.payment_invalid_booking,
                    Toast.LENGTH_LONG
            ).show();

            navigateToHome();
            return;
        }

        findViewById(R.id.btnConfirmationHome)
                .setOnClickListener(view -> navigateToHome());

        // Return to home when the system back button is pressed.
        getOnBackPressedDispatcher().addCallback(
                this,
                new OnBackPressedCallback(true) {

                    @Override
                    public void handleOnBackPressed() {

                        navigateToHome();
                    }
                }
        );

    }

    /**
     * Reads confirmed booking details and displays
     * the server-provided payment amounts.
     */
    private boolean displayConfirmationDetails() {

        Intent intent = getIntent();

        long bookingId = intent.getLongExtra(
                PaymentActivity.EXTRA_BOOKING_ID,
                -1L
        );

        String startTime = intent.getStringExtra(
                PaymentActivity.EXTRA_START_TIME
        );

        String endTime = intent.getStringExtra(
                PaymentActivity.EXTRA_END_TIME
        );

        String estimatedValue = intent.getStringExtra(
                PaymentActivity.EXTRA_ESTIMATED_AMOUNT
        );

        String advanceValue = intent.getStringExtra(
                PaymentActivity.EXTRA_ADVANCE_AMOUNT
        );

        if (bookingId <= 0
                || isBlank(startTime)
                || isBlank(endTime)
                || isBlank(estimatedValue)
                || isBlank(advanceValue)) {

            return false;
        }

        BigDecimal estimatedAmount;
        BigDecimal advanceAmount;

        try {

            estimatedAmount =
                    new BigDecimal(estimatedValue);

            advanceAmount =
                    new BigDecimal(advanceValue);

        } catch (NumberFormatException exception) {

            return false;
        }

        if (estimatedAmount.signum() <= 0
                || advanceAmount.signum() <= 0
                || advanceAmount.compareTo(estimatedAmount) > 0) {

            return false;
        }

        BigDecimal remainingAmount =
                estimatedAmount.subtract(advanceAmount);

        setText(
                R.id.tvConfirmationBookingId,
                getString(
                        R.string.payment_booking_id,
                        bookingId
                )
        );

        setText(
                R.id.tvConfirmationStartTime,
                getString(
                        R.string.confirmation_start_time,
                        formatDateTime(startTime)
                )
        );

        setText(
                R.id.tvConfirmationEndTime,
                getString(
                        R.string.confirmation_end_time,
                        formatDateTime(endTime)
                )
        );

        setText(
                R.id.tvConfirmationEstimated,
                getString(
                        R.string.confirmation_estimated,
                        formatCurrency(estimatedAmount)
                )
        );

        setText(
                R.id.tvConfirmationAdvance,
                getString(
                        R.string.confirmation_advance,
                        formatCurrency(advanceAmount)
                )
        );

        setText(
                R.id.tvConfirmationRemaining,
                getString(
                        R.string.confirmation_remaining,
                        formatCurrency(remainingAmount)
                )
        );

        return true;
    }

    private void setText(int viewId, String value) {

        TextView textView = findViewById(viewId);
        textView.setText(value);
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

    /**
     * Returns to the home screen and clears
     * the completed booking navigation stack.
     */
    private void navigateToHome() {

        Intent intent = new Intent(
                this,
                HomeActivity.class
        );

        intent.setFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
        );

        startActivity(intent);
        finish();
    }


}