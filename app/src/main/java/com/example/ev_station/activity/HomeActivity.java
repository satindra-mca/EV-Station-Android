package com.example.ev_station.activity;

import android.content.Intent;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.PopupMenu;

import com.example.ev_station.R;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.SessionNavigator;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.example.ev_station.utils.BottomNavigationHelper;

/**
 * Authenticated USER dashboard.
 *
 * Handles session validation, charging station navigation
 * and secure logout.
 */
public class HomeActivity extends AppCompatActivity {

    // Secure session management.
    private SessionManager sessionManager;

    // Dashboard views.
    private TextView tvUserGreeting;
    private ImageView ivMenu;
    private ImageView ivHomeNotifications;
    private EditText etHomeSearch;
    private ImageView ivHomeSearchAction;

    // Charging station navigation views.
    private TextView tvViewAllStations;
    private LinearLayout layoutBrowseStations;
    private LinearLayout layoutNearbyStations;

    // Booking, payment history, and favourites navigation views.
    private LinearLayout layoutMyBookings;
    private LinearLayout layoutPaymentHistory;
    private LinearLayout layoutFavourites;

    private BottomNavigationHelper bottomNavigationHelper;

    // Prevent blocking the main UI thread.
    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    // Dashboard state.
    private boolean isLoggingOut = false;
    private boolean isSessionValid = false;
    private boolean isOpeningDashboardScreen = false;

    // Prevent outdated session validation results.
    private int validationGeneration = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_home);

        sessionManager = new SessionManager(
                getApplicationContext()
        );

        initializeViews();

        bottomNavigationHelper = new BottomNavigationHelper(
                this,
                BottomNavigationHelper.Tab.HOME
        );

        setupListeners();

        setDashboardActionsEnabled(false);
    }

    /**
     * Initialize dashboard and navigation views.
     */
    private void initializeViews() {

        tvUserGreeting =
                findViewById(R.id.tvUserGreeting);

        ivMenu =
                findViewById(R.id.ivMenu);

        ivHomeNotifications =
                findViewById(R.id.ivHomeNotifications);

        etHomeSearch =
                findViewById(R.id.etHomeSearch);

        ivHomeSearchAction =
                findViewById(R.id.ivHomeSearchAction);

        tvViewAllStations =
                findViewById(R.id.tvViewAllStations);

        layoutBrowseStations =
                findViewById(R.id.layoutBrowseStations);

        layoutNearbyStations =
                findViewById(R.id.layoutNearbyStations);

        layoutMyBookings =
                findViewById(R.id.layoutMyBookings);

        layoutPaymentHistory =
                findViewById(R.id.layoutPaymentHistory);

        layoutFavourites =
                findViewById(R.id.layoutFavourites);
    }

    /**
     * Configure dashboard menu and navigation actions.
     */
    private void setupListeners() {

        ivMenu.setOnClickListener(
                this::showHomeMenu
        );

        ivHomeNotifications.setOnClickListener(
                view -> openMyBookings()
        );

        ivHomeSearchAction.setOnClickListener(
                view -> openStationSearch()
        );

        etHomeSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null
                    && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                    && event.getAction() == KeyEvent.ACTION_DOWN)) {
                openStationSearch();
                return true;
            }
            return false;
        });

        tvViewAllStations.setOnClickListener(
                view -> openStationList()
        );

        layoutBrowseStations.setOnClickListener(
                view -> openStationList()
        );

        layoutNearbyStations.setOnClickListener(
                view -> openMap()
        );

        layoutMyBookings.setOnClickListener(
                view -> openMyBookings()
        );

        layoutPaymentHistory.setOnClickListener(
                view -> openPaymentHistory()
        );

        layoutFavourites.setOnClickListener(
                view -> openFavourites()
        );
    }
    /**
     * Validate the session whenever the dashboard
     * becomes active.
     */
    @Override
    protected void onResume() {

        super.onResume();

        isOpeningDashboardScreen = false;

        bottomNavigationHelper.onResume();

        if (!isLoggingOut) {

            validateSession();
        }
    }

    /**
     * Disable dashboard actions while the activity
     * is not in the foreground.
     */
    @Override
    protected void onPause() {

        super.onPause();

        validationGeneration++;

        isSessionValid = false;

        setDashboardActionsEnabled(false);
    }

    /**
     * Validate the authenticated USER session
     * outside the main UI thread.
     */
    private void validateSession() {

        if (isFinishing()
                || isDestroyed()
                || isLoggingOut) {

            return;
        }

        isSessionValid = false;

        setDashboardActionsEnabled(false);

        final int currentGeneration =
                ++validationGeneration;

        sessionExecutor.execute(() -> {

            String role = sessionManager.getRole();

            String name = sessionManager.getName();

            boolean validSession =
                    "USER".equals(role)
                            && name != null
                            && !name.trim().isEmpty();

            runOnUiThread(() -> {

                if (isFinishing()
                        || isDestroyed()
                        || isLoggingOut
                        || currentGeneration
                        != validationGeneration) {

                    return;
                }

                if (!validSession) {

                    SessionNavigator.navigateToLogin(
                            HomeActivity.this
                    );

                    return;
                }

                isSessionValid = true;

                tvUserGreeting.setText(
                        getString(
                                R.string.home_user_greeting,
                                name
                        )
                );

                setDashboardActionsEnabled(true);
            });
        });
    }

    /**
     * Enables or disables authenticated dashboard actions.
     */
    private void setDashboardActionsEnabled(boolean enabled) {

        ivMenu.setEnabled(enabled);

        ivHomeNotifications.setEnabled(enabled);

        etHomeSearch.setEnabled(enabled);

        ivHomeSearchAction.setEnabled(enabled);

        tvViewAllStations.setEnabled(enabled);

        layoutBrowseStations.setEnabled(enabled);

        layoutNearbyStations.setEnabled(enabled);

        layoutMyBookings.setEnabled(enabled);

        layoutPaymentHistory.setEnabled(enabled);

        layoutFavourites.setEnabled(enabled);

        bottomNavigationHelper.setNavigationEnabled(enabled);
    }
    /**
     * Open the charging station map after session validation.
     */
    private void openMap() {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        isOpeningDashboardScreen = true;

        setDashboardActionsEnabled(false);

        Intent intent = new Intent(
                HomeActivity.this,
                MapActivity.class
        );

        startActivity(intent);
    }
    /**
     * Open the charging station list.
     *
     * Prevent duplicate navigation and restrict access
     * until the USER session has been validated.
     */
    private void openStationList() {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        isOpeningDashboardScreen = true;

        setDashboardActionsEnabled(false);

        Intent intent = new Intent(
                HomeActivity.this,
                StationListActivity.class
        );

        startActivity(intent);
    }

    /**
     * Opens booking history after session validation.
     *
     * Prevents duplicate navigation and restricts access
     * until the authenticated USER session is validated.
     */
    private void openMyBookings() {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        isOpeningDashboardScreen = true;

        setDashboardActionsEnabled(false);

        Intent intent = new Intent(
                HomeActivity.this,
                MyBookingsActivity.class
        );

        startActivity(intent);
    }

    /**
     * Opens simulated payment history after
     * successful USER session validation.
     *
     * Prevents duplicate dashboard navigation.
     */
    private void openPaymentHistory() {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        isOpeningDashboardScreen = true;

        setDashboardActionsEnabled(false);

        Intent intent = new Intent(
                HomeActivity.this,
                PaymentHistoryActivity.class
        );

        startActivity(intent);
    }

    private void openStationSearch() {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        isOpeningDashboardScreen = true;
        setDashboardActionsEnabled(false);

        String query = etHomeSearch.getText() == null
                ? ""
                : etHomeSearch.getText().toString().trim();

        startActivity(StationListActivity.createSearchIntent(HomeActivity.this, query));
    }

    private void openFavourites() {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        isOpeningDashboardScreen = true;
        setDashboardActionsEnabled(false);

        startActivity(new Intent(HomeActivity.this, FavouritesActivity.class));
    }

    private void openProfile() {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        isOpeningDashboardScreen = true;
        setDashboardActionsEnabled(false);

        startActivity(new Intent(HomeActivity.this, ProfileActivity.class));
    }


    /**
     * Display dashboard popup menu.
     */
    private void showHomeMenu(View anchor) {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen) {

            return;
        }

        PopupMenu popupMenu =
                new PopupMenu(this, anchor);

        popupMenu.getMenuInflater().inflate(
                R.menu.home_menu,
                popupMenu.getMenu()
        );

        popupMenu.setOnMenuItemClickListener(item -> {

            int itemId = item.getItemId();
            if (itemId == R.id.action_profile) {
                openProfile();
                return true;
            } else if (itemId == R.id.action_favourites) {
                openFavourites();
                return true;
            } else if (itemId == R.id.action_wallet) {
                openPaymentHistory();
                return true;
            } else if (itemId == R.id.action_logout) {
                showLogoutConfirmation();
                return true;
            }

            return false;
        });

        popupMenu.show();
    }

    /**
     * Confirm logout before clearing the session.
     */
    private void showLogoutConfirmation() {

        if (!isSessionValid
                || isLoggingOut
                || isOpeningDashboardScreen) {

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

    /**
     * Clear encrypted session data and return
     * to the authentication screen.
     */
    private void performLogout() {

        if (isLoggingOut
                || isOpeningDashboardScreen
                || isFinishing()
                || isDestroyed()) {

            return;
        }

        isLoggingOut = true;

        isSessionValid = false;

        validationGeneration++;

        setDashboardActionsEnabled(false);

        sessionExecutor.execute(() -> {

            boolean sessionCleared =
                    sessionManager.clearSession();

            runOnUiThread(() -> {

                if (isFinishing() || isDestroyed()) {
                    return;
                }

                if (!sessionCleared) {

                    isLoggingOut = false;

                    Toast.makeText(
                            HomeActivity.this,
                            R.string.logout_failed,
                            Toast.LENGTH_SHORT
                    ).show();

                    validateSession();

                    return;
                }

                Toast.makeText(
                        HomeActivity.this,
                        R.string.logout_success,
                        Toast.LENGTH_SHORT
                ).show();

                SessionNavigator.navigateToLogin(
                        HomeActivity.this
                );
            });
        });
    }

    /**
     * Release background session resources.
     */
    @Override
    protected void onDestroy() {

        validationGeneration++;

        sessionExecutor.shutdown();

        super.onDestroy();
    }
}
