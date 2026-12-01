package com.example.ev_station.activity;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;
import androidx.core.content.ContextCompat;

import com.example.ev_station.R;
import com.example.ev_station.model.response.ApiErrorResponse;
import com.example.ev_station.model.response.BookingHistoryResponse;
import com.example.ev_station.model.response.ChargerResponse;
import com.example.ev_station.model.response.ChargingStationResponse;
import com.example.ev_station.model.response.ConnectorResponse;
import com.example.ev_station.repository.OwnerRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.ApiErrorParser;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Authenticated OWNER dashboard.
 *
 * Enforces OWNER session validation, loads the assigned charging station
 * and summary counts, handles loading/empty/error/401 states, and provides
 * secure logout and navigation to owner operations.
 */
public class OwnerDashboardActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private OwnerRepository ownerRepository;

    // Header views
    private TextView tvOwnerGreeting;
    private ImageView ivOwnerRefresh;
    private ImageView ivOwnerMenu;

    // State containers
    private LinearLayout layoutOwnerLoading;
    private LinearLayout layoutOwnerMessage;
    private ScrollView layoutOwnerContent;

    // Message views
    private TextView tvOwnerMessageTitle;
    private TextView tvOwnerMessageBody;
    private MaterialButton btnOwnerRetry;
    private MaterialButton btnOwnerErrorLogout;

    // Assigned station views
    private TextView tvOwnerStationName;
    private TextView tvOwnerStationStatus;
    private TextView tvOwnerStationMeta;
    private TextView tvOwnerStationAddress;
    private TextView tvOwnerStationCoordinates;
    private TextView tvOwnerStationSource;

    // Summary count views
    private TextView tvOwnerChargersCount;
    private TextView tvOwnerConnectorsCount;
    private TextView tvOwnerTodayCount;
    private TextView tvOwnerTomorrowCount;

    // Navigation cards & logout
    private MaterialCardView cardSummaryChargers;
    private MaterialCardView cardSummaryConnectors;
    private MaterialCardView cardSummaryToday;
    private MaterialCardView cardSummaryTomorrow;
    private MaterialCardView cardManageChargers;
    private MaterialCardView cardManageConnectors;
    private MaterialCardView cardTodayBookings;
    private MaterialCardView cardTomorrowBookings;
    private MaterialButton btnOwnerLogout;

    // Active API calls
    private Call<ChargingStationResponse> stationCall;
    private Call<List<ChargerResponse>> chargersCall;
    private Call<List<ConnectorResponse>> connectorsCall;
    private Call<List<BookingHistoryResponse>> todayBookingsCall;
    private Call<List<BookingHistoryResponse>> tomorrowBookingsCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean isLoggingOut = false;
    private boolean isSessionValid = false;
    private boolean requestInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isOpeningScreen = false;
    private int validationGeneration = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_owner_dashboard);

        sessionManager = new SessionManager(
                getApplicationContext()
        );
        ownerRepository = new OwnerRepository(this);

        initializeViews();
        setupListeners();
        setDashboardActionsEnabled(false);
        showLoading();
    }

    private void initializeViews() {
        tvOwnerGreeting = findViewById(R.id.tvOwnerGreeting);
        ivOwnerRefresh = findViewById(R.id.ivOwnerRefresh);
        ivOwnerMenu = findViewById(R.id.ivOwnerMenu);

        layoutOwnerLoading = findViewById(R.id.layoutOwnerLoading);
        layoutOwnerMessage = findViewById(R.id.layoutOwnerMessage);
        layoutOwnerContent = findViewById(R.id.layoutOwnerContent);

        tvOwnerMessageTitle = findViewById(R.id.tvOwnerMessageTitle);
        tvOwnerMessageBody = findViewById(R.id.tvOwnerMessageBody);
        btnOwnerRetry = findViewById(R.id.btnOwnerRetry);
        btnOwnerErrorLogout = findViewById(R.id.btnOwnerErrorLogout);

        tvOwnerStationName = findViewById(R.id.tvOwnerStationName);
        tvOwnerStationStatus = findViewById(R.id.tvOwnerStationStatus);
        tvOwnerStationMeta = findViewById(R.id.tvOwnerStationMeta);
        tvOwnerStationAddress = findViewById(R.id.tvOwnerStationAddress);
        tvOwnerStationCoordinates = findViewById(R.id.tvOwnerStationCoordinates);
        tvOwnerStationSource = findViewById(R.id.tvOwnerStationSource);

        tvOwnerChargersCount = findViewById(R.id.tvOwnerChargersCount);
        tvOwnerConnectorsCount = findViewById(R.id.tvOwnerConnectorsCount);
        tvOwnerTodayCount = findViewById(R.id.tvOwnerTodayCount);
        tvOwnerTomorrowCount = findViewById(R.id.tvOwnerTomorrowCount);

        cardSummaryChargers = findViewById(R.id.cardSummaryChargers);
        cardSummaryConnectors = findViewById(R.id.cardSummaryConnectors);
        cardSummaryToday = findViewById(R.id.cardSummaryToday);
        cardSummaryTomorrow = findViewById(R.id.cardSummaryTomorrow);

        cardManageChargers = findViewById(R.id.cardManageChargers);
        cardManageConnectors = findViewById(R.id.cardManageConnectors);
        cardTodayBookings = findViewById(R.id.cardTodayBookings);
        cardTomorrowBookings = findViewById(R.id.cardTomorrowBookings);
        btnOwnerLogout = findViewById(R.id.btnOwnerLogout);
    }

    private void setupListeners() {
        ivOwnerMenu.setOnClickListener(this::showOwnerMenu);
        ivOwnerRefresh.setOnClickListener(view -> refreshDashboard());
        btnOwnerRetry.setOnClickListener(view -> refreshDashboard());
        btnOwnerLogout.setOnClickListener(view -> showLogoutConfirmation());
        btnOwnerErrorLogout.setOnClickListener(view -> showLogoutConfirmation());

        View.OnClickListener openChargers = view -> openOwnerChargers();
        View.OnClickListener openConnectors = view -> openOwnerConnectors();
        View.OnClickListener openToday = view ->
                openOwnerBookings(OwnerBookingsActivity.DAY_TODAY);
        View.OnClickListener openTomorrow = view ->
                openOwnerBookings(OwnerBookingsActivity.DAY_TOMORROW);

        cardSummaryChargers.setOnClickListener(openChargers);
        cardManageChargers.setOnClickListener(openChargers);
        cardSummaryConnectors.setOnClickListener(openConnectors);
        cardManageConnectors.setOnClickListener(openConnectors);
        cardSummaryToday.setOnClickListener(openToday);
        cardTodayBookings.setOnClickListener(openToday);
        cardSummaryTomorrow.setOnClickListener(openTomorrow);
        cardTomorrowBookings.setOnClickListener(openTomorrow);
    }

    @Override
    protected void onResume() {
        super.onResume();

        isOpeningScreen = false;

        if (!isLoggingOut && !navigatingToLogin) {
            validateSessionAndLoad();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        validationGeneration++;
        isSessionValid = false;
        setDashboardActionsEnabled(false);
    }

    private void refreshDashboard() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }
        validateSessionAndLoad();
    }

    private void validateSessionAndLoad() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        isSessionValid = false;
        setDashboardActionsEnabled(false);
        showLoading();

        final int currentGeneration = ++validationGeneration;

        sessionExecutor.execute(() -> {
            boolean loggedIn = sessionManager.isLoggedIn();
            String role = loggedIn ? sessionManager.getRole() : null;
            String name = loggedIn ? sessionManager.getName() : null;

            boolean validSession =
                    loggedIn
                            && "OWNER".equals(role)
                            && name != null
                            && !name.trim().isEmpty();

            runOnUiThread(() -> {
                if (!isActivityAvailable()
                        || currentGeneration != validationGeneration) {
                    return;
                }

                if (!loggedIn || role == null) {
                    navigateToLoginExpired();
                    return;
                }

                if (!"OWNER".equals(role)) {
                    showMessage(
                            getString(R.string.owner_access_denied_title),
                            getString(R.string.owner_access_denied_message),
                            false,
                            true
                    );
                    return;
                }

                if (!validSession) {
                    navigateToLoginExpired();
                    return;
                }

                isSessionValid = true;
                tvOwnerGreeting.setText(
                        getString(R.string.owner_greeting, name.trim())
                );
                setDashboardActionsEnabled(true);
                fetchAssignedStation();
            });
        });
    }

    private void fetchAssignedStation() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        cancelActiveRequests();
        requestInProgress = true;
        showLoading();

        stationCall = ownerRepository.getOwnerStation();
        stationCall.enqueue(new Callback<ChargingStationResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ChargingStationResponse> call,
                    @NonNull Response<ChargingStationResponse> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != stationCall) {
                    return;
                }

                stationCall = null;
                requestInProgress = false;

                if (response.isSuccessful()) {
                    ChargingStationResponse station = response.body();
                    if (station == null || station.getId() == null) {
                        showMessage(
                                getString(R.string.owner_load_error_title),
                                getString(R.string.owner_invalid_response),
                                true,
                                true
                        );
                        return;
                    }

                    bindStationDetails(station);
                    showDashboardContent();
                    fetchSummaryCounts();
                } else {
                    handleStationHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ChargingStationResponse> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != stationCall) {
                    return;
                }

                stationCall = null;
                requestInProgress = false;
                handleNetworkFailure(throwable);
            }
        });
    }

    private void bindStationDetails(ChargingStationResponse station) {
        String unknown = getString(R.string.owner_station_unknown);

        tvOwnerStationName.setText(safeText(station.getCpoName(), unknown));
        bindStationStatus(station.getStatus());

        String ownership = safeText(station.getGovtPrivate(), unknown);
        tvOwnerStationMeta.setText(
                getString(
                        R.string.owner_station_id_meta,
                        station.getId(),
                        ownership
                )
        );

        tvOwnerStationAddress.setText(buildAddress(station, unknown));

        if (station.getLatitude() != null && station.getLongitude() != null) {
            tvOwnerStationCoordinates.setVisibility(View.VISIBLE);
            tvOwnerStationCoordinates.setText(
                    getString(
                            R.string.owner_station_coordinates,
                            station.getLatitude(),
                            station.getLongitude()
                    )
            );
        } else {
            tvOwnerStationCoordinates.setVisibility(View.GONE);
        }

        if (station.getSource() != null && !station.getSource().trim().isEmpty()) {
            tvOwnerStationSource.setVisibility(View.VISIBLE);
            tvOwnerStationSource.setText(
                    getString(
                            R.string.owner_station_source,
                            station.getSource().trim()
                    )
            );
        } else {
            tvOwnerStationSource.setVisibility(View.GONE);
        }

        resetSummaryPlaceholders();
    }

    private void bindStationStatus(String rawStatus) {
        String normalized = rawStatus == null
                ? ""
                : rawStatus.trim().toUpperCase(Locale.ROOT);

        if (normalized.isEmpty()) {
            tvOwnerStationStatus.setText(getString(R.string.owner_station_unknown));
            tvOwnerStationStatus.setTextColor(
                    ContextCompat.getColor(this, R.color.ev_text_secondary)
            );
            return;
        }

        tvOwnerStationStatus.setText(normalized);
        int colorRes = "ACTIVE".equals(normalized)
                ? R.color.ev_success
                : R.color.ev_error;
        tvOwnerStationStatus.setTextColor(
                ContextCompat.getColor(this, colorRes)
        );
    }

    private String buildAddress(
            ChargingStationResponse station,
            String fallback
    ) {
        List<String> parts = new ArrayList<>();
        addUniquePart(parts, station.getLocation());
        addUniquePart(parts, station.getCityVillage());
        addUniquePart(parts, station.getDistrict());
        addUniquePart(parts, station.getState());
        return parts.isEmpty() ? fallback : TextUtils.join(", ", parts);
    }

    private void addUniquePart(List<String> parts, String value) {
        if (value == null) {
            return;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        for (String existing : parts) {
            if (existing.toLowerCase(Locale.ROOT).contains(lower)) {
                return;
            }
        }
        parts.add(trimmed);
    }

    private String safeText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    private void resetSummaryPlaceholders() {
        String placeholder = getString(R.string.owner_summary_placeholder);
        tvOwnerChargersCount.setText(placeholder);
        tvOwnerConnectorsCount.setText(placeholder);
        tvOwnerTodayCount.setText(placeholder);
        tvOwnerTomorrowCount.setText(placeholder);
    }

    private void fetchSummaryCounts() {
        if (!isActivityAvailable()) {
            return;
        }

        chargersCall = ownerRepository.getOwnerChargers();
        chargersCall.enqueue(createCountCallback(
                () -> chargersCall,
                () -> chargersCall = null,
                tvOwnerChargersCount
        ));

        connectorsCall = ownerRepository.getOwnerConnectors();
        connectorsCall.enqueue(createCountCallback(
                () -> connectorsCall,
                () -> connectorsCall = null,
                tvOwnerConnectorsCount
        ));

        todayBookingsCall = ownerRepository.getTodayBookings();
        todayBookingsCall.enqueue(createCountCallback(
                () -> todayBookingsCall,
                () -> todayBookingsCall = null,
                tvOwnerTodayCount
        ));

        tomorrowBookingsCall = ownerRepository.getTomorrowBookings();
        tomorrowBookingsCall.enqueue(createCountCallback(
                () -> tomorrowBookingsCall,
                () -> tomorrowBookingsCall = null,
                tvOwnerTomorrowCount
        ));
    }

    private <T> Callback<List<T>> createCountCallback(
            CallSupplier<T> currentCallSupplier,
            Runnable clearCall,
            TextView targetView
    ) {
        return new Callback<List<T>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<T>> call,
                    @NonNull Response<List<T>> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != currentCallSupplier.get()) {
                    return;
                }
                clearCall.run();

                if (response.isSuccessful() && response.body() != null) {
                    targetView.setText(
                            String.valueOf(response.body().size())
                    );
                } else if (response.code() == 401) {
                    handleUnauthorized();
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<T>> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != currentCallSupplier.get()) {
                    return;
                }
                clearCall.run();
            }
        };
    }

    private interface CallSupplier<T> {
        Call<List<T>> get();
    }

    private void handleStationHttpError(
            Response<ChargingStationResponse> response
    ) {
        int code = response.code();

        if (code == 401) {
            handleUnauthorized();
            return;
        }

        if (code == 403) {
            showMessage(
                    getString(R.string.owner_access_denied_title),
                    getString(R.string.owner_access_denied_message),
                    false,
                    true
            );
            return;
        }

        if (code == 404) {
            ApiErrorResponse apiError = ApiErrorParser.parseError(response);
            String message = apiError != null
                    && apiError.getMessage() != null
                    && !apiError.getMessage().trim().isEmpty()
                    ? apiError.getMessage().trim()
                    : getString(R.string.owner_station_not_assigned_message);

            showMessage(
                    getString(R.string.owner_station_not_assigned_title),
                    message,
                    true,
                    true
            );
            return;
        }

        ApiErrorResponse apiError = ApiErrorParser.parseError(response);
        String message = ApiErrorParser.getErrorMessage(code, apiError);
        showMessage(
                getString(R.string.owner_load_error_title),
                message,
                true,
                true
        );
    }

    private void handleUnauthorized() {
        isSessionValid = false;
        setDashboardActionsEnabled(false);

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
                            getString(R.string.owner_access_denied_title),
                            getString(R.string.owner_access_denied_message),
                            false,
                            true
                    );
                } else {
                    isSessionValid = true;
                    setDashboardActionsEnabled(true);
                    showMessage(
                            getString(R.string.owner_load_error_title),
                            getString(R.string.owner_unauthorized),
                            true,
                            true
                    );
                }
            });
        });
    }

    private void handleNetworkFailure(Throwable throwable) {
        String message;
        if (throwable instanceof SocketTimeoutException) {
            message = getString(R.string.api_timeout_error);
        } else if (throwable instanceof IOException) {
            message = getString(R.string.api_network_error);
        } else {
            message = getString(R.string.api_unexpected_error);
        }

        showMessage(
                getString(R.string.owner_load_error_title),
                message,
                true,
                true
        );
    }

    private void showLoading() {
        layoutOwnerLoading.setVisibility(View.VISIBLE);
        layoutOwnerMessage.setVisibility(View.GONE);
        layoutOwnerContent.setVisibility(View.GONE);
    }

    private void showDashboardContent() {
        layoutOwnerLoading.setVisibility(View.GONE);
        layoutOwnerMessage.setVisibility(View.GONE);
        layoutOwnerContent.setVisibility(View.VISIBLE);
    }

    private void showMessage(
            String title,
            String body,
            boolean showRetry,
            boolean showLogout
    ) {
        layoutOwnerLoading.setVisibility(View.GONE);
        layoutOwnerContent.setVisibility(View.GONE);
        layoutOwnerMessage.setVisibility(View.VISIBLE);

        tvOwnerMessageTitle.setText(title);
        tvOwnerMessageBody.setText(body);
        btnOwnerRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
        btnOwnerErrorLogout.setVisibility(showLogout ? View.VISIBLE : View.GONE);
    }

    private void openOwnerChargers() {
        if (!isSessionValid
                || isLoggingOut
                || navigatingToLogin
                || isOpeningScreen) {
            return;
        }
        isOpeningScreen = true;
        startActivity(OwnerChargersActivity.createIntent(this));
    }

    private void openOwnerConnectors() {
        if (!isSessionValid
                || isLoggingOut
                || navigatingToLogin
                || isOpeningScreen) {
            return;
        }
        isOpeningScreen = true;
        startActivity(OwnerConnectorsActivity.createIntent(this));
    }

    private void openOwnerBookings(int initialDay) {
        if (!isSessionValid
                || isLoggingOut
                || navigatingToLogin
                || isOpeningScreen) {
            return;
        }
        isOpeningScreen = true;
        startActivity(OwnerBookingsActivity.createIntent(this, initialDay));
    }

    private void setDashboardActionsEnabled(boolean enabled) {
        ivOwnerMenu.setEnabled(enabled);
        ivOwnerRefresh.setEnabled(enabled);
        btnOwnerLogout.setEnabled(enabled);
        cardSummaryChargers.setEnabled(enabled);
        cardSummaryConnectors.setEnabled(enabled);
        cardSummaryToday.setEnabled(enabled);
        cardSummaryTomorrow.setEnabled(enabled);
        cardManageChargers.setEnabled(enabled);
        cardManageConnectors.setEnabled(enabled);
        cardTodayBookings.setEnabled(enabled);
        cardTomorrowBookings.setEnabled(enabled);
    }

    private void showOwnerMenu(View anchor) {
        if (!isSessionValid || isLoggingOut) {
            return;
        }

        PopupMenu popupMenu = new PopupMenu(this, anchor);
        popupMenu.getMenuInflater().inflate(
                R.menu.owner_menu,
                popupMenu.getMenu()
        );

        popupMenu.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_owner_refresh) {
                refreshDashboard();
                return true;
            }
            if (itemId == R.id.action_owner_logout) {
                showLogoutConfirmation();
                return true;
            }
            return false;
        });

        popupMenu.show();
    }

    private void showLogoutConfirmation() {
        if (isLoggingOut || navigatingToLogin) {
            return;
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.logout_title)
                .setMessage(R.string.logout_message)
                .setNegativeButton(
                        R.string.logout_cancel,
                        (dialog, which) -> dialog.dismiss()
                )
                .setPositiveButton(
                        R.string.logout,
                        (dialog, which) -> performLogout()
                )
                .show();
    }

    private void performLogout() {
        if (isLoggingOut || isFinishing() || isDestroyed()) {
            return;
        }

        isLoggingOut = true;
        isSessionValid = false;
        validationGeneration++;
        cancelActiveRequests();
        setDashboardActionsEnabled(false);

        sessionExecutor.execute(() -> {
            boolean sessionCleared = sessionManager.clearSession();

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }

                if (!sessionCleared) {
                    isLoggingOut = false;
                    Toast.makeText(
                            OwnerDashboardActivity.this,
                            R.string.logout_failed,
                            Toast.LENGTH_SHORT
                    ).show();
                    validateSessionAndLoad();
                    return;
                }

                Toast.makeText(
                        OwnerDashboardActivity.this,
                        R.string.logout_success,
                        Toast.LENGTH_SHORT
                ).show();

                SessionNavigator.navigateToLogin(
                        OwnerDashboardActivity.this
                );
            });
        });
    }

    private void navigateToLoginExpired() {
        if (!isActivityAvailable()) {
            return;
        }

        navigatingToLogin = true;
        isSessionValid = false;
        cancelActiveRequests();
        setDashboardActionsEnabled(false);

        Toast.makeText(
                this,
                R.string.owner_session_expired,
                Toast.LENGTH_SHORT
        ).show();

        SessionNavigator.navigateToLogin(this);
    }

    private boolean isActivityAvailable() {
        return !isFinishing()
                && !isDestroyed()
                && !isLoggingOut
                && !navigatingToLogin;
    }

    private void cancelActiveRequests() {
        if (stationCall != null) {
            stationCall.cancel();
            stationCall = null;
        }
        if (chargersCall != null) {
            chargersCall.cancel();
            chargersCall = null;
        }
        if (connectorsCall != null) {
            connectorsCall.cancel();
            connectorsCall = null;
        }
        if (todayBookingsCall != null) {
            todayBookingsCall.cancel();
            todayBookingsCall = null;
        }
        if (tomorrowBookingsCall != null) {
            tomorrowBookingsCall.cancel();
            tomorrowBookingsCall = null;
        }
        requestInProgress = false;
    }

    @Override
    protected void onDestroy() {
        validationGeneration++;
        cancelActiveRequests();
        sessionExecutor.shutdownNow();
        super.onDestroy();
    }
}
