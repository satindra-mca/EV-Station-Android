package com.example.ev_station.activity;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;

import com.example.ev_station.R;
import com.example.ev_station.model.response.AdminDashboardResponse;
import com.example.ev_station.model.response.ApiErrorResponse;
import com.example.ev_station.repository.AdminRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.ApiErrorParser;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Authenticated ADMIN dashboard.
 *
 * Enforces ADMIN session validation, fetches live system statistics from
 * GET /api/admin/dashboard, handles loading/empty/error/401 states, and
 * provides secure logout.
 */
public class AdminDashboardActivity extends AppCompatActivity {

    private SessionManager sessionManager;
    private AdminRepository adminRepository;

    private TextView tvAdminGreeting;
    private ImageView ivAdminRefresh;
    private ImageView ivAdminMenu;

    private LinearLayout layoutAdminLoading;
    private LinearLayout layoutAdminMessage;
    private ScrollView layoutAdminContent;

    private TextView tvAdminMessageTitle;
    private TextView tvAdminMessageBody;
    private MaterialButton btnAdminRetry;
    private MaterialButton btnAdminErrorLogout;

    private TextView tvStatTotalAccounts;
    private TextView tvStatTotalUsers;
    private TextView tvStatTotalOwners;
    private TextView tvStatTotalAdmins;
    private TextView tvStatTotalStations;
    private TextView tvStatAssignedStations;
    private TextView tvStatTotalChargers;
    private TextView tvStatTotalConnectors;
    private TextView tvStatTotalBookings;
    private TextView tvStatTodayBookings;

    private MaterialCardView cardAdminUsers;
    private MaterialCardView cardAdminOwners;
    private MaterialCardView cardAdminStations;
    private MaterialCardView cardAdminChargers;
    private MaterialCardView cardAdminConnectors;
    private MaterialButton btnAdminLogout;

    private Call<AdminDashboardResponse> dashboardCall;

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

        setContentView(R.layout.activity_admin_dashboard);

        sessionManager = new SessionManager(getApplicationContext());
        adminRepository = new AdminRepository(this);

        initializeViews();
        setupListeners();
        setDashboardActionsEnabled(false);
        showLoading();
    }

    private void initializeViews() {
        tvAdminGreeting = findViewById(R.id.tvAdminGreeting);
        ivAdminRefresh = findViewById(R.id.ivAdminRefresh);
        ivAdminMenu = findViewById(R.id.ivAdminMenu);

        layoutAdminLoading = findViewById(R.id.layoutAdminLoading);
        layoutAdminMessage = findViewById(R.id.layoutAdminMessage);
        layoutAdminContent = findViewById(R.id.layoutAdminContent);

        tvAdminMessageTitle = findViewById(R.id.tvAdminMessageTitle);
        tvAdminMessageBody = findViewById(R.id.tvAdminMessageBody);
        btnAdminRetry = findViewById(R.id.btnAdminRetry);
        btnAdminErrorLogout = findViewById(R.id.btnAdminErrorLogout);

        tvStatTotalAccounts = findViewById(R.id.tvStatTotalAccounts);
        tvStatTotalUsers = findViewById(R.id.tvStatTotalUsers);
        tvStatTotalOwners = findViewById(R.id.tvStatTotalOwners);
        tvStatTotalAdmins = findViewById(R.id.tvStatTotalAdmins);
        tvStatTotalStations = findViewById(R.id.tvStatTotalStations);
        tvStatAssignedStations = findViewById(R.id.tvStatAssignedStations);
        tvStatTotalChargers = findViewById(R.id.tvStatTotalChargers);
        tvStatTotalConnectors = findViewById(R.id.tvStatTotalConnectors);
        tvStatTotalBookings = findViewById(R.id.tvStatTotalBookings);
        tvStatTodayBookings = findViewById(R.id.tvStatTodayBookings);

        cardAdminUsers = findViewById(R.id.cardAdminUsers);
        cardAdminOwners = findViewById(R.id.cardAdminOwners);
        cardAdminStations = findViewById(R.id.cardAdminStations);
        cardAdminChargers = findViewById(R.id.cardAdminChargers);
        cardAdminConnectors = findViewById(R.id.cardAdminConnectors);
        btnAdminLogout = findViewById(R.id.btnAdminLogout);
    }

    private void setupListeners() {
        ivAdminMenu.setOnClickListener(this::showAdminMenu);
        ivAdminRefresh.setOnClickListener(view -> refreshDashboard());
        btnAdminRetry.setOnClickListener(view -> refreshDashboard());
        btnAdminLogout.setOnClickListener(view -> showLogoutConfirmation());
        btnAdminErrorLogout.setOnClickListener(view -> showLogoutConfirmation());

        cardAdminUsers.setOnClickListener(v ->
                openAdminScreen(AdminUsersActivity.createIntent(this)));
        cardAdminOwners.setOnClickListener(v ->
                openAdminScreen(AdminOwnersActivity.createIntent(this)));
        cardAdminStations.setOnClickListener(v ->
                openAdminScreen(AdminStationsActivity.createIntent(this)));
        cardAdminChargers.setOnClickListener(v ->
                openAdminScreen(AdminChargersActivity.createIntent(this, null)));
        cardAdminConnectors.setOnClickListener(v ->
                openAdminScreen(AdminConnectorsActivity.createIntent(this, null, null)));
    }

    private void openAdminScreen(android.content.Intent intent) {
        if (!isSessionValid
                || isLoggingOut
                || navigatingToLogin
                || isOpeningScreen) {
            return;
        }
        isOpeningScreen = true;
        startActivity(intent);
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
                            && "ADMIN".equals(role)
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

                if (!"ADMIN".equals(role)) {
                    showMessage(
                            getString(R.string.admin_access_denied_title),
                            getString(R.string.admin_access_denied_message),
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
                tvAdminGreeting.setText(
                        getString(R.string.admin_greeting, name.trim())
                );
                setDashboardActionsEnabled(true);
                fetchDashboardStats();
            });
        });
    }

    private void fetchDashboardStats() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        cancelActiveRequests();
        requestInProgress = true;
        showLoading();

        dashboardCall = adminRepository.getDashboardStats();
        dashboardCall.enqueue(new Callback<AdminDashboardResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<AdminDashboardResponse> call,
                    @NonNull Response<AdminDashboardResponse> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != dashboardCall) {
                    return;
                }

                dashboardCall = null;
                requestInProgress = false;

                if (response.isSuccessful()) {
                    AdminDashboardResponse stats = response.body();
                    if (stats == null) {
                        showMessage(
                                getString(R.string.admin_empty_title),
                                getString(R.string.admin_empty_message),
                                true,
                                true
                        );
                        return;
                    }

                    bindStatistics(stats);
                    showDashboardContent();
                } else {
                    handleHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<AdminDashboardResponse> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != dashboardCall) {
                    return;
                }

                dashboardCall = null;
                requestInProgress = false;
                handleNetworkFailure(throwable);
            }
        });
    }

    private void bindStatistics(AdminDashboardResponse stats) {
        tvStatTotalAccounts.setText(formatStat(stats.getTotalAccounts()));
        tvStatTotalUsers.setText(formatStat(stats.getTotalUsers()));
        tvStatTotalOwners.setText(formatStat(stats.getTotalOwners()));
        tvStatTotalAdmins.setText(formatStat(stats.getTotalAdmins()));
        tvStatTotalStations.setText(formatStat(stats.getTotalStations()));
        tvStatAssignedStations.setText(formatStat(stats.getAssignedStations()));
        tvStatTotalChargers.setText(formatStat(stats.getTotalChargers()));
        tvStatTotalConnectors.setText(formatStat(stats.getTotalConnectors()));
        tvStatTotalBookings.setText(formatStat(stats.getTotalBookings()));
        tvStatTodayBookings.setText(formatStat(stats.getTodayBookings()));
    }

    private String formatStat(Long value) {
        return value == null
                ? getString(R.string.admin_stat_placeholder)
                : String.valueOf(value);
    }

    private void handleHttpError(Response<AdminDashboardResponse> response) {
        int code = response.code();

        if (code == 401) {
            handleUnauthorized();
            return;
        }

        if (code == 403) {
            showMessage(
                    getString(R.string.admin_access_denied_title),
                    getString(R.string.admin_access_denied_message),
                    false,
                    true
            );
            return;
        }

        ApiErrorResponse apiError = ApiErrorParser.parseError(response);
        String message = ApiErrorParser.getErrorMessage(code, apiError);
        showMessage(
                getString(R.string.admin_load_error_title),
                message,
                true,
                true
        );
    }

    private void handleUnauthorized() {
        isSessionValid = false;
        cancelActiveRequests();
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
                } else if (!"ADMIN".equals(role)) {
                    showMessage(
                            getString(R.string.admin_access_denied_title),
                            getString(R.string.admin_access_denied_message),
                            false,
                            true
                    );
                } else {
                    isSessionValid = true;
                    setDashboardActionsEnabled(true);
                    showMessage(
                            getString(R.string.admin_load_error_title),
                            getString(R.string.admin_unauthorized),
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
                getString(R.string.admin_load_error_title),
                message,
                true,
                true
        );
    }

    private void showLoading() {
        layoutAdminLoading.setVisibility(View.VISIBLE);
        layoutAdminMessage.setVisibility(View.GONE);
        layoutAdminContent.setVisibility(View.GONE);
    }

    private void showDashboardContent() {
        layoutAdminLoading.setVisibility(View.GONE);
        layoutAdminMessage.setVisibility(View.GONE);
        layoutAdminContent.setVisibility(View.VISIBLE);
    }

    private void showMessage(
            String title,
            String body,
            boolean showRetry,
            boolean showLogout
    ) {
        layoutAdminLoading.setVisibility(View.GONE);
        layoutAdminContent.setVisibility(View.GONE);
        layoutAdminMessage.setVisibility(View.VISIBLE);

        tvAdminMessageTitle.setText(title);
        tvAdminMessageBody.setText(body);
        btnAdminRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
        btnAdminErrorLogout.setVisibility(showLogout ? View.VISIBLE : View.GONE);
    }

    private void setDashboardActionsEnabled(boolean enabled) {
        ivAdminMenu.setEnabled(enabled);
        ivAdminRefresh.setEnabled(enabled);
        btnAdminLogout.setEnabled(enabled);
        cardAdminUsers.setEnabled(enabled);
        cardAdminOwners.setEnabled(enabled);
        cardAdminStations.setEnabled(enabled);
        cardAdminChargers.setEnabled(enabled);
        cardAdminConnectors.setEnabled(enabled);
    }

    private void showAdminMenu(View anchor) {
        if (!isSessionValid || isLoggingOut) {
            return;
        }

        PopupMenu popupMenu = new PopupMenu(this, anchor);
        popupMenu.getMenuInflater().inflate(
                R.menu.admin_menu,
                popupMenu.getMenu()
        );

        popupMenu.setOnMenuItemClickListener(item -> {
            int itemId = item.getItemId();
            if (itemId == R.id.action_admin_refresh) {
                refreshDashboard();
                return true;
            }
            if (itemId == R.id.action_admin_logout) {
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
                            AdminDashboardActivity.this,
                            R.string.logout_failed,
                            Toast.LENGTH_SHORT
                    ).show();
                    validateSessionAndLoad();
                    return;
                }

                Toast.makeText(
                        AdminDashboardActivity.this,
                        R.string.logout_success,
                        Toast.LENGTH_SHORT
                ).show();

                SessionNavigator.navigateToLogin(
                        AdminDashboardActivity.this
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
                R.string.admin_session_expired,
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
        if (dashboardCall != null) {
            dashboardCall.cancel();
            dashboardCall = null;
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
