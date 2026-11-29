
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
import com.example.ev_station.adapter.BookingAdapter;
import com.example.ev_station.model.response.BookingHistoryResponse;
import com.example.ev_station.repository.BookingRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import com.example.ev_station.utils.BottomNavigationHelper;

/**
 * Displays booking history for the authenticated user.
 *
 * Handles session validation, asynchronous API requests,
 * loading states, empty states and network errors.
 */
public class MyBookingsActivity extends AppCompatActivity {

    private ImageView ivBookingsBack;

    private TextView tvBookingCount;
    private TextView tvBookingsMessage;

    private RecyclerView rvBookings;

    private LinearLayout layoutBookingsLoading;
    private LinearLayout layoutBookingsMessage;

    private MaterialButton btnBookingsRetry;

    private BookingAdapter bookingAdapter;
    private BookingRepository bookingRepository;
    private SessionManager sessionManager;

    private BottomNavigationHelper bottomNavigationHelper;

    private boolean openingBookingDetails = false;

    private Call<List<BookingHistoryResponse>> bookingCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean navigatingToLogin = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_my_bookings);

        sessionManager = new SessionManager(this);
        bookingRepository = new BookingRepository(this);

        initializeViews();
        bottomNavigationHelper = new BottomNavigationHelper(
                this,
                BottomNavigationHelper.Tab.BOOKINGS
        );

        setupRecyclerView();

        setupListeners();

        showLoading();
        setupRecyclerView();
        setupListeners();

        showLoading();
    }

    @Override
    protected void onResume() {

        super.onResume();

        openingBookingDetails = false;

        bottomNavigationHelper.onResume();

        if (!requestInProgress && !navigatingToLogin) {

            validateSessionAndLoadBookings();
        }
    }

    @Override
    protected void onPause() {

        bottomNavigationHelper.setNavigationEnabled(false);

        super.onPause();
    }


    /**
     * Initializes screen views.
     */
    private void initializeViews() {

        ivBookingsBack = findViewById(
                R.id.ivBookingsBack
        );

        tvBookingCount = findViewById(
                R.id.tvBookingCount
        );

        tvBookingsMessage = findViewById(
                R.id.tvBookingsMessage
        );

        rvBookings = findViewById(
                R.id.rvBookings
        );

        layoutBookingsLoading = findViewById(
                R.id.layoutBookingsLoading
        );

        layoutBookingsMessage = findViewById(
                R.id.layoutBookingsMessage
        );

        btnBookingsRetry = findViewById(
                R.id.btnBookingsRetry
        );
    }

    /**
     * Configures the booking RecyclerView.
     */
    private void setupRecyclerView() {

        bookingAdapter = new BookingAdapter();

        bookingAdapter.setOnBookingClickListener(
                this::openBookingDetails
        );

        rvBookings.setLayoutManager(
                new LinearLayoutManager(this)
        );

        rvBookings.setAdapter(bookingAdapter);
    }

    /**
     * Opens the selected booking details screen.
     */
    private void openBookingDetails(
            BookingHistoryResponse booking) {

        if (!isActivityAvailable()
                || requestInProgress
                || openingBookingDetails
                || booking == null
                || booking.getBookingId() == null
                || booking.getBookingId() <= 0) {

            return;
        }

        openingBookingDetails = true;

        startActivity(
                BookingDetailsActivity.createIntent(
                        this,
                        booking.getBookingId()
                )
        );
    }

    /**
     * Configures back navigation and retry actions.
     */
    private void setupListeners() {

        ivBookingsBack.setOnClickListener(
                view -> finish()
        );

        btnBookingsRetry.setOnClickListener(view -> {

            if (!requestInProgress
                    && !navigatingToLogin) {

                validateSessionAndLoadBookings();
            }
        });
    }

    /**
     * Validates the encrypted session on a worker thread
     * before requesting booking history.
     */
    private void validateSessionAndLoadBookings() {

        if (!isActivityAvailable()
                || requestInProgress) {

            return;
        }

        requestInProgress = true;
        bottomNavigationHelper.setNavigationEnabled(false);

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

                    bookingAdapter.setBookings(null);

                    showMessage(
                            R.string.booking_access_denied,
                            false
                    );

                    return;
                }
                // Enable navigation after successful USER session validation.
                bottomNavigationHelper.setNavigationEnabled(true);

                fetchBookings();
            });
        });
    }

    /**
     * Retrieves booking history asynchronously.
     */
    private void fetchBookings() {

        if (!isActivityAvailable()
                || requestInProgress) {

            return;
        }

        cancelBookingRequest();

        requestInProgress = true;

        showLoading();

        bookingCall =
                bookingRepository.getMyBookings();

        bookingCall.enqueue(
                new Callback<List<BookingHistoryResponse>>() {

                    @Override
                    public void onResponse(
                            @NonNull Call<List<BookingHistoryResponse>> call,
                            @NonNull Response<List<BookingHistoryResponse>> response
                    ) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != bookingCall) {

                            return;
                        }

                        bookingCall = null;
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
                            @NonNull Throwable throwable
                    ) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != bookingCall) {

                            return;
                        }

                        bookingCall = null;
                        requestInProgress = false;

                        handleNetworkFailure(throwable);
                    }
                });
    }

    /**
     * Handles a successful booking history response.
     */
    private void handleSuccessfulResponse(
            List<BookingHistoryResponse> bookings) {

        if (bookings == null) {

            bookingAdapter.setBookings(null);

            showMessage(
                    R.string.bookings_load_error,
                    true
            );

            return;
        }

        bookingAdapter.setBookings(bookings);

        int bookingCount =
                bookingAdapter.getItemCount();

        if (bookingCount == 0) {

            showMessage(
                    R.string.no_bookings_found,
                    true
            );

            return;
        }

        showBookingList(bookingCount);
    }

    /**
     * Handles HTTP errors returned by the backend.
     */
    private void handleHttpError(int statusCode) {

        bookingAdapter.setBookings(null);

        if (statusCode == 401) {

            handleUnauthorized();

        } else if (statusCode == 403) {

            showMessage(
                    R.string.booking_access_denied,
                    false
            );

        } else {

            showMessage(
                    R.string.bookings_load_error,
                    true
            );
        }
    }

    /**
     * Rechecks the current session after HTTP 401.
     *
     * Preserves a potentially newer valid session.
     */
    private void handleUnauthorized() {

        bottomNavigationHelper.setNavigationEnabled(false);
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
                    // Preserve navigation for a valid USER session.
                    bottomNavigationHelper.setNavigationEnabled(true);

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

        bookingAdapter.setBookings(null);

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

        layoutBookingsLoading.setVisibility(View.VISIBLE);

        layoutBookingsMessage.setVisibility(View.GONE);

        rvBookings.setVisibility(View.GONE);

        tvBookingCount.setVisibility(View.GONE);
    }

    /**
     * Displays the booking list and record count.
     */
    private void showBookingList(int bookingCount) {

        layoutBookingsLoading.setVisibility(View.GONE);

        layoutBookingsMessage.setVisibility(View.GONE);

        rvBookings.setVisibility(View.VISIBLE);

        tvBookingCount.setText(
                getString(
                        R.string.booking_count,
                        bookingCount
                )
        );

        tvBookingCount.setVisibility(View.VISIBLE);
    }

    /**
     * Displays an empty or error state.
     */
    private void showMessage(
            int messageResId,
            boolean showRetry) {

        layoutBookingsLoading.setVisibility(View.GONE);

        rvBookings.setVisibility(View.GONE);

        tvBookingCount.setVisibility(View.GONE);

        layoutBookingsMessage.setVisibility(View.VISIBLE);

        tvBookingsMessage.setText(messageResId);

        btnBookingsRetry.setVisibility(
                showRetry ? View.VISIBLE : View.GONE
        );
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

        cancelBookingRequest();

        bookingAdapter.setBookings(null);

        Toast.makeText(
                this,
                R.string.booking_session_expired,
                Toast.LENGTH_SHORT
        ).show();

        SessionNavigator.navigateToLogin(this);
    }

    /**
     * Checks whether UI updates are still permitted.
     */
    private boolean isActivityAvailable() {

        return !isFinishing()
                && !isDestroyed()
                && !navigatingToLogin;
    }

    /**
     * Cancels the active booking history request.
     */
    private void cancelBookingRequest() {

        if (bookingCall != null) {

            bookingCall.cancel();

            bookingCall = null;
        }
    }

    @Override
    protected void onDestroy() {

        cancelBookingRequest();

        sessionExecutor.shutdownNow();

        super.onDestroy();
    }
}
