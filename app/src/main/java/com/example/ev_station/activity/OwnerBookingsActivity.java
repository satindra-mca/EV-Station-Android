package com.example.ev_station.activity;

import android.content.Context;
import android.content.Intent;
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
import com.example.ev_station.adapter.OwnerBookingAdapter;
import com.example.ev_station.model.response.ApiErrorResponse;
import com.example.ev_station.model.response.BookingHistoryResponse;
import com.example.ev_station.repository.OwnerRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.ApiErrorParser;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Displays Today's and Tomorrow's bookings for the owner's assigned station.
 */
public class OwnerBookingsActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_DAY = "initial_day";
    public static final int DAY_TODAY = 0;
    public static final int DAY_TOMORROW = 1;

    private ImageView ivOwnerBookingsBack;
    private TextView tvOwnerBookingCount;
    private TabLayout tabOwnerBookings;
    private LinearLayout layoutOwnerBookingsLoading;
    private LinearLayout layoutOwnerBookingsMessage;
    private TextView tvOwnerBookingsMessage;
    private MaterialButton btnOwnerBookingsRetry;
    private RecyclerView rvOwnerBookings;

    private OwnerBookingAdapter bookingAdapter;
    private OwnerRepository ownerRepository;
    private SessionManager sessionManager;

    private Call<List<BookingHistoryResponse>> bookingsCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private int selectedDay = DAY_TODAY;
    private boolean requestInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isSessionValid = false;

    public static Intent createIntent(Context context, int initialDay) {
        Intent intent = new Intent(context, OwnerBookingsActivity.class);
        intent.putExtra(EXTRA_INITIAL_DAY, initialDay);
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_owner_bookings);

        int requestedDay = getIntent().getIntExtra(EXTRA_INITIAL_DAY, DAY_TODAY);
        selectedDay = requestedDay == DAY_TOMORROW ? DAY_TOMORROW : DAY_TODAY;

        sessionManager = new SessionManager(getApplicationContext());
        ownerRepository = new OwnerRepository(this);

        initializeViews();
        setupTabs();
        setupRecyclerView();
        setupListeners();
        showLoading();
    }

    private void initializeViews() {
        ivOwnerBookingsBack = findViewById(R.id.ivOwnerBookingsBack);
        tvOwnerBookingCount = findViewById(R.id.tvOwnerBookingCount);
        tabOwnerBookings = findViewById(R.id.tabOwnerBookings);
        layoutOwnerBookingsLoading =
                findViewById(R.id.layoutOwnerBookingsLoading);
        layoutOwnerBookingsMessage =
                findViewById(R.id.layoutOwnerBookingsMessage);
        tvOwnerBookingsMessage = findViewById(R.id.tvOwnerBookingsMessage);
        btnOwnerBookingsRetry = findViewById(R.id.btnOwnerBookingsRetry);
        rvOwnerBookings = findViewById(R.id.rvOwnerBookings);
    }

    private void setupTabs() {
        TabLayout.Tab todayTab = tabOwnerBookings.newTab()
                .setText(R.string.owner_bookings_tab_today);
        TabLayout.Tab tomorrowTab = tabOwnerBookings.newTab()
                .setText(R.string.owner_bookings_tab_tomorrow);

        tabOwnerBookings.addTab(todayTab, selectedDay == DAY_TODAY);
        tabOwnerBookings.addTab(tomorrowTab, selectedDay == DAY_TOMORROW);

        tabOwnerBookings.addOnTabSelectedListener(
                new TabLayout.OnTabSelectedListener() {
                    @Override
                    public void onTabSelected(TabLayout.Tab tab) {
                        int newDay = tab.getPosition() == DAY_TOMORROW
                                ? DAY_TOMORROW
                                : DAY_TODAY;
                        if (newDay != selectedDay) {
                            selectedDay = newDay;
                            if (isSessionValid) {
                                fetchBookings();
                            } else {
                                validateSessionAndLoad();
                            }
                        }
                    }

                    @Override
                    public void onTabUnselected(TabLayout.Tab tab) {
                    }

                    @Override
                    public void onTabReselected(TabLayout.Tab tab) {
                        if (!requestInProgress) {
                            validateSessionAndLoad();
                        }
                    }
                }
        );
    }

    private void setupRecyclerView() {
        bookingAdapter = new OwnerBookingAdapter();
        rvOwnerBookings.setLayoutManager(new LinearLayoutManager(this));
        rvOwnerBookings.setAdapter(bookingAdapter);
    }

    private void setupListeners() {
        ivOwnerBookingsBack.setOnClickListener(v -> finish());
        btnOwnerBookingsRetry.setOnClickListener(v -> validateSessionAndLoad());
    }

    @Override
    protected void onResume() {
        super.onResume();

        if (!requestInProgress && !navigatingToLogin) {
            validateSessionAndLoad();
        }
    }

    private void validateSessionAndLoad() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        isSessionValid = false;
        showLoading();

        sessionExecutor.execute(() -> {
            boolean loggedIn = sessionManager.isLoggedIn();
            String role = loggedIn ? sessionManager.getRole() : null;

            runOnUiThread(() -> {
                if (!isActivityAvailable()) {
                    return;
                }

                if (!loggedIn || role == null) {
                    navigateToLoginExpired();
                    return;
                }

                if (!"OWNER".equals(role)) {
                    bookingAdapter.setBookings(null);
                    showMessage(
                            getString(R.string.owner_access_denied_message),
                            false
                    );
                    return;
                }

                isSessionValid = true;
                fetchBookings();
            });
        });
    }

    private void fetchBookings() {
        if (!isActivityAvailable()) {
            return;
        }

        cancelBookingRequest();
        requestInProgress = true;
        showLoading();

        final int requestDay = selectedDay;
        bookingsCall = requestDay == DAY_TOMORROW
                ? ownerRepository.getTomorrowBookings()
                : ownerRepository.getTodayBookings();

        bookingsCall.enqueue(new Callback<List<BookingHistoryResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<BookingHistoryResponse>> call,
                    @NonNull Response<List<BookingHistoryResponse>> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != bookingsCall) {
                    return;
                }
                bookingsCall = null;
                requestInProgress = false;

                if (response.isSuccessful()) {
                    handleBookingsLoaded(response.body(), requestDay);
                } else {
                    handleHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<BookingHistoryResponse>> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != bookingsCall) {
                    return;
                }
                bookingsCall = null;
                requestInProgress = false;
                bookingAdapter.setBookings(null);
                showMessage(getNetworkErrorMessage(throwable), true);
            }
        });
    }

    private void handleBookingsLoaded(
            List<BookingHistoryResponse> bookings,
            int requestDay
    ) {
        if (bookings == null) {
            bookingAdapter.setBookings(null);
            showMessage(
                    getString(R.string.owner_bookings_load_error),
                    true
            );
            return;
        }

        bookingAdapter.setBookings(bookings);
        int count = bookingAdapter.getItemCount();

        if (count == 0) {
            int emptyRes = requestDay == DAY_TOMORROW
                    ? R.string.owner_bookings_empty_tomorrow
                    : R.string.owner_bookings_empty_today;
            showMessage(getString(emptyRes), false);
            return;
        }

        showBookingList(count);
    }

    private void handleHttpError(Response<?> response) {
        bookingAdapter.setBookings(null);
        int code = response.code();

        if (code == 401) {
            handleUnauthorized();
            return;
        }
        if (code == 403) {
            showMessage(
                    getString(R.string.owner_access_denied_message),
                    false
            );
            return;
        }

        ApiErrorResponse apiError = ApiErrorParser.parseError(response);
        showMessage(
                ApiErrorParser.getErrorMessage(code, apiError),
                true
        );
    }

    private void handleUnauthorized() {
        isSessionValid = false;

        sessionExecutor.execute(() -> {
            boolean loggedIn = sessionManager.isLoggedIn();
            String role = loggedIn ? sessionManager.getRole() : null;

            runOnUiThread(() -> {
                if (!isActivityAvailable()) {
                    return;
                }

                if (!loggedIn || role == null) {
                    navigateToLoginExpired();
                } else if (!"OWNER".equals(role)) {
                    showMessage(
                            getString(R.string.owner_access_denied_message),
                            false
                    );
                } else {
                    isSessionValid = true;
                    showMessage(
                            getString(R.string.owner_unauthorized),
                            true
                    );
                }
            });
        });
    }

    private String getNetworkErrorMessage(Throwable throwable) {
        if (throwable instanceof SocketTimeoutException) {
            return getString(R.string.api_timeout_error);
        }
        if (throwable instanceof IOException) {
            return getString(R.string.api_network_error);
        }
        return getString(R.string.api_unexpected_error);
    }

    private void showLoading() {
        layoutOwnerBookingsLoading.setVisibility(View.VISIBLE);
        layoutOwnerBookingsMessage.setVisibility(View.GONE);
        rvOwnerBookings.setVisibility(View.GONE);
        tvOwnerBookingCount.setVisibility(View.GONE);
    }

    private void showBookingList(int count) {
        layoutOwnerBookingsLoading.setVisibility(View.GONE);
        layoutOwnerBookingsMessage.setVisibility(View.GONE);
        rvOwnerBookings.setVisibility(View.VISIBLE);
        tvOwnerBookingCount.setVisibility(View.VISIBLE);
        tvOwnerBookingCount.setText(
                getString(R.string.owner_bookings_count, count)
        );
    }

    private void showMessage(String message, boolean showRetry) {
        layoutOwnerBookingsLoading.setVisibility(View.GONE);
        rvOwnerBookings.setVisibility(View.GONE);
        tvOwnerBookingCount.setVisibility(View.GONE);
        layoutOwnerBookingsMessage.setVisibility(View.VISIBLE);

        tvOwnerBookingsMessage.setText(message);
        btnOwnerBookingsRetry.setVisibility(
                showRetry ? View.VISIBLE : View.GONE
        );
    }

    private void navigateToLoginExpired() {
        if (!isActivityAvailable()) {
            return;
        }
        navigatingToLogin = true;
        isSessionValid = false;
        cancelBookingRequest();
        Toast.makeText(
                this,
                R.string.owner_session_expired,
                Toast.LENGTH_SHORT
        ).show();
        SessionNavigator.navigateToLogin(this);
    }

    private boolean isActivityAvailable() {
        return !isFinishing() && !isDestroyed() && !navigatingToLogin;
    }

    private void cancelBookingRequest() {
        if (bookingsCall != null) {
            bookingsCall.cancel();
            bookingsCall = null;
        }
        requestInProgress = false;
    }

    @Override
    protected void onDestroy() {
        cancelBookingRequest();
        sessionExecutor.shutdownNow();
        super.onDestroy();
    }
}
