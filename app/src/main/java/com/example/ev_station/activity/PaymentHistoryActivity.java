package com.example.ev_station.activity;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ev_station.R;
import com.example.ev_station.adapter.PaymentHistoryAdapter;
import com.example.ev_station.model.response.BookingHistoryResponse;
import com.example.ev_station.repository.BookingRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.BottomNavigationHelper;
import com.example.ev_station.utils.PaymentHistoryCalculator;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Displays simulated payment history for the
 * authenticated user.
 *
 * Reuses the existing booking history API.
 * No real financial transactions are processed.
 */
public class PaymentHistoryActivity extends AppCompatActivity {

    private ImageView ivPaymentHistoryBack;

    private MaterialCardView cardPaymentSummary;

    private TextView tvPaymentNetPaid;
    private TextView tvPaymentTotalPaid;
    private TextView tvPaymentTotalRefunded;
    private TextView tvPaymentTotalCharges;
    private TextView tvPaymentCount;
    private TextView tvPaymentMessage;

    private LinearLayout layoutPaymentRecordsHeader;
    private LinearLayout layoutPaymentLoading;
    private LinearLayout layoutPaymentMessage;

    private RecyclerView rvPaymentHistory;

    private MaterialButton btnPaymentRetry;

    private PaymentHistoryAdapter paymentAdapter;
    private BookingRepository bookingRepository;
    private SessionManager sessionManager;
    private BottomNavigationHelper bottomNavigationHelper;

    private Call<List<BookingHistoryResponse>> paymentCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean navigatingToLogin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_payment_history);

        sessionManager = new SessionManager(this);
        bookingRepository = new BookingRepository(this);

        initializeViews();
        bottomNavigationHelper = new BottomNavigationHelper(this, BottomNavigationHelper.Tab.WALLET);
        setupRecyclerView();
        setupListeners();

        showLoading();
    }

    @Override
    protected void onResume() {

        super.onResume();
        bottomNavigationHelper.onResume();

        if (!requestInProgress && !navigatingToLogin) {

            validateSessionAndLoadPayments();
        }
    }

    @Override
    protected void onPause() {
        bottomNavigationHelper.setNavigationEnabled(false);
        super.onPause();
    }

    /**
     * Initializes all payment history views.
     */
    private void initializeViews() {

        ivPaymentHistoryBack = findViewById(
                R.id.ivPaymentHistoryBack
        );

        cardPaymentSummary = findViewById(
                R.id.cardPaymentSummary
        );

        tvPaymentNetPaid = findViewById(
                R.id.tvPaymentNetPaid
        );

        tvPaymentTotalPaid = findViewById(
                R.id.tvPaymentTotalPaid
        );

        tvPaymentTotalRefunded = findViewById(
                R.id.tvPaymentTotalRefunded
        );

        tvPaymentTotalCharges = findViewById(
                R.id.tvPaymentTotalCharges
        );

        tvPaymentCount = findViewById(
                R.id.tvPaymentCount
        );

        tvPaymentMessage = findViewById(
                R.id.tvPaymentMessage
        );

        layoutPaymentRecordsHeader = findViewById(
                R.id.layoutPaymentRecordsHeader
        );

        layoutPaymentLoading = findViewById(
                R.id.layoutPaymentLoading
        );

        layoutPaymentMessage = findViewById(
                R.id.layoutPaymentMessage
        );

        rvPaymentHistory = findViewById(
                R.id.rvPaymentHistory
        );

        btnPaymentRetry = findViewById(
                R.id.btnPaymentRetry
        );
    }

    /**
     * Configures the payment history RecyclerView.
     */
    private void setupRecyclerView() {

        paymentAdapter = new PaymentHistoryAdapter();

        rvPaymentHistory.setLayoutManager(
                new LinearLayoutManager(this)
        );

        rvPaymentHistory.setAdapter(paymentAdapter);
    }

    /**
     * Configures back navigation and retry actions.
     */
    private void setupListeners() {

        ivPaymentHistoryBack.setOnClickListener(
                view -> finish()
        );

        btnPaymentRetry.setOnClickListener(view -> {

            if (!requestInProgress && !navigatingToLogin) {

                validateSessionAndLoadPayments();
            }
        });
    }

    /**
     * Validates the current USER session before
     * requesting payment history.
     */
    private void validateSessionAndLoadPayments() {

        if (!isActivityAvailable()
                || requestInProgress) {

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

                    paymentAdapter.setPayments(null);

                    showMessage(
                            R.string.booking_access_denied,
                            false
                    );

                    return;
                }

                bottomNavigationHelper.setNavigationEnabled(true);
                fetchPayments();
            });
        });
    }

    /**
     * Retrieves existing booking history through
     * the authenticated REST API.
     */
    private void fetchPayments() {

        if (!isActivityAvailable()
                || requestInProgress) {

            return;
        }

        cancelPaymentRequest();

        requestInProgress = true;

        showLoading();

        paymentCall = bookingRepository.getMyBookings();

        paymentCall.enqueue(
                new Callback<List<BookingHistoryResponse>>() {

                    @Override
                    public void onResponse(
                            @NonNull Call<List<BookingHistoryResponse>> call,
                            @NonNull Response<List<BookingHistoryResponse>> response) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != paymentCall) {

                            return;
                        }

                        paymentCall = null;
                        requestInProgress = false;

                        if (response.isSuccessful()) {

                            handleSuccessfulResponse(
                                    response.body()
                            );

                        } else {

                            handleHttpError(
                                    response.code()
                            );
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<List<BookingHistoryResponse>> call,
                            @NonNull Throwable throwable) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != paymentCall) {

                            return;
                        }

                        paymentCall = null;
                        requestInProgress = false;

                        handleNetworkFailure(throwable);
                    }
                });
    }

    /**
     * Filters completed simulated payments and
     * updates the payment summary.
     */
    private void handleSuccessfulResponse(
            List<BookingHistoryResponse> bookings) {

        if (bookings == null) {

            paymentAdapter.setPayments(null);

            showMessage(
                    R.string.payment_history_error,
                    true
            );

            return;
        }

        paymentAdapter.setPayments(bookings);

        updatePaymentSummary(bookings);

        int paymentCount =
                paymentAdapter.getItemCount();

        if (paymentCount == 0) {

            showMessage(
                    R.string.payment_history_empty,
                    true
            );

            cardPaymentSummary.setVisibility(
                    View.VISIBLE
            );

            return;
        }

        showPaymentList(paymentCount);
    }

    /**
     * Calculates totals using backend-provided amounts.
     */
    private void updatePaymentSummary(
            List<BookingHistoryResponse> bookings) {

        BigDecimal totalPaid =
                PaymentHistoryCalculator
                        .calculateTotalPaid(bookings);

        BigDecimal totalRefunded =
                PaymentHistoryCalculator
                        .calculateTotalRefunded(bookings);

        BigDecimal netPaid =
                PaymentHistoryCalculator
                        .calculateNetPaid(bookings);

        BigDecimal totalCharges =
                PaymentHistoryCalculator
                        .calculateTotalCancellationCharges(bookings);

        tvPaymentTotalPaid.setText(
                formatAmount(totalPaid)
        );

        tvPaymentTotalRefunded.setText(
                formatAmount(totalRefunded)
        );

        tvPaymentNetPaid.setText(
                formatAmount(netPaid)
        );

        tvPaymentTotalCharges.setText(
                formatAmount(totalCharges)
        );
    }

    /**
     * Handles HTTP errors.
     */
    private void handleHttpError(int statusCode) {

        paymentAdapter.setPayments(null);

        if (statusCode == 401) {

            handleUnauthorized();

        } else if (statusCode == 403) {

            showMessage(
                    R.string.booking_access_denied,
                    false
            );

        } else {

            showMessage(
                    R.string.payment_history_error,
                    true
            );
        }
    }

    /**
     * Rechecks the session after HTTP 401.
     * Preserves a potentially newer valid session.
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

                    showMessage(
                            R.string.booking_access_denied,
                            false
                    );

                } else {

                    showMessage(
                            R.string.station_unauthorized,
                            true
                    );
                }
            });
        });
    }

    /**
     * Handles network and unexpected API failures.
     */
    private void handleNetworkFailure(
            Throwable throwable) {

        paymentAdapter.setPayments(null);

        if (throwable instanceof SocketTimeoutException) {

            showMessage(
                    R.string.api_timeout_error,
                    true
            );

        } else if (throwable instanceof IOException) {

            showMessage(
                    R.string.booking_network_error,
                    true
            );

        } else {

            showMessage(
                    R.string.api_unexpected_error,
                    true
            );
        }
    }

    /**
     * Displays the loading state.
     */
    private void showLoading() {

        layoutPaymentLoading.setVisibility(
                View.VISIBLE
        );

        layoutPaymentMessage.setVisibility(
                View.GONE
        );

        rvPaymentHistory.setVisibility(
                View.GONE
        );

        cardPaymentSummary.setVisibility(
                View.GONE
        );

        layoutPaymentRecordsHeader.setVisibility(
                View.GONE
        );
    }

    /**
     * Displays payment summary and payment records.
     */
    private void showPaymentList(int paymentCount) {

        layoutPaymentLoading.setVisibility(
                View.GONE
        );

        layoutPaymentMessage.setVisibility(
                View.GONE
        );

        cardPaymentSummary.setVisibility(
                View.VISIBLE
        );

        layoutPaymentRecordsHeader.setVisibility(
                View.VISIBLE
        );

        rvPaymentHistory.setVisibility(
                View.VISIBLE
        );

        tvPaymentCount.setText(
                getString(
                        R.string.payment_history_count,
                        paymentCount
                )
        );
    }

    /**
     * Displays empty or error states.
     */
    private void showMessage(
            int messageResId,
            boolean showRetry) {

        layoutPaymentLoading.setVisibility(
                View.GONE
        );

        rvPaymentHistory.setVisibility(
                View.GONE
        );

        cardPaymentSummary.setVisibility(
                View.GONE
        );

        layoutPaymentRecordsHeader.setVisibility(
                View.GONE
        );

        layoutPaymentMessage.setVisibility(
                View.VISIBLE
        );

        tvPaymentMessage.setText(messageResId);

        btnPaymentRetry.setVisibility(
                showRetry ? View.VISIBLE : View.GONE
        );
    }

    /**
     * Formats amounts with two decimal places.
     */
    private String formatAmount(BigDecimal amount) {

        BigDecimal safeAmount = amount == null
                ? BigDecimal.ZERO
                : amount;

        return "₹" + safeAmount
                .setScale(2, RoundingMode.HALF_UP)
                .toPlainString();
    }

    /**
     * Redirects unauthenticated users to login.
     */
    private void navigateToLogin() {

        if (!isActivityAvailable()) {
            return;
        }

        navigatingToLogin = true;
        bottomNavigationHelper.setNavigationEnabled(false);

        cancelPaymentRequest();

        paymentAdapter.setPayments(null);

        Toast.makeText(
                this,
                R.string.booking_session_expired,
                Toast.LENGTH_SHORT
        ).show();

        SessionNavigator.navigateToLogin(this);
    }

    /**
     * Checks whether Activity UI updates are allowed.
     */
    private boolean isActivityAvailable() {

        return !isFinishing()
                && !isDestroyed()
                && !navigatingToLogin;
    }

    /**
     * Cancels the active payment history request.
     */
    private void cancelPaymentRequest() {

        if (paymentCall != null) {

            paymentCall.cancel();

            paymentCall = null;
        }
    }

    @Override
    protected void onDestroy() {

        cancelPaymentRequest();

        sessionExecutor.shutdownNow();

        super.onDestroy();
    }
}
