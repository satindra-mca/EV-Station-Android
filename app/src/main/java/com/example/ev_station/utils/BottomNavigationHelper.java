
package com.example.ev_station.utils;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.widget.TextView;

import androidx.core.content.ContextCompat;

import com.example.ev_station.R;
import com.example.ev_station.activity.HomeActivity;
import com.example.ev_station.activity.MyBookingsActivity;
import com.example.ev_station.activity.PaymentHistoryActivity;
import com.example.ev_station.activity.ProfileActivity;
import com.example.ev_station.activity.StationListActivity;

/**
 * Manages shared bottom navigation across user dashboard screens.
 *
 * Provides active tab highlighting, navigation state management
 * and duplicate navigation prevention.
 */
public final class BottomNavigationHelper {

    public enum Tab {
        HOME,
        STATIONS,
        BOOKINGS,
        WALLET,
        PROFILE
    }

    private final Activity activity;
    private final Tab activeTab;

    private final TextView navHome;
    private final TextView navStations;
    private final TextView navBookings;
    private final TextView navWallet;
    private final TextView navProfile;

    private boolean navigationEnabled = false;
    private boolean navigationInProgress = false;

    public BottomNavigationHelper(
            Activity activity,
            Tab activeTab
    ) {

        this.activity = activity;
        this.activeTab = activeTab;

        navHome = activity.findViewById(R.id.navHome);
        navStations = activity.findViewById(R.id.navStations);
        navBookings = activity.findViewById(R.id.navBookings);
        navWallet = activity.findViewById(R.id.navWallet);
        navProfile = activity.findViewById(R.id.navProfile);

        setupListeners();
        updateTabStyles();
        updateNavigationState();
    }

    /**
     * Configures navigation actions.
     */
    private void setupListeners() {

        navHome.setOnClickListener(
                view -> navigateTo(Tab.HOME)
        );

        navStations.setOnClickListener(
                view -> navigateTo(Tab.STATIONS)
        );

        navBookings.setOnClickListener(
                view -> navigateTo(Tab.BOOKINGS)
        );

        navWallet.setOnClickListener(
                view -> navigateTo(Tab.WALLET)
        );

        navProfile.setOnClickListener(
                view -> navigateTo(Tab.PROFILE)
        );
    }

    /**
     * Highlights the currently selected tab.
     */
    private void updateTabStyles() {

        applyTabStyle(navHome, Tab.HOME);
        applyTabStyle(navStations, Tab.STATIONS);
        applyTabStyle(navBookings, Tab.BOOKINGS);
        applyTabStyle(navWallet, Tab.WALLET);
        applyTabStyle(navProfile, Tab.PROFILE);
    }

    private void applyTabStyle(
            TextView tabView,
            Tab tab
    ) {

        boolean selected = activeTab == tab;

        int iconColor = ContextCompat.getColor(
                activity,
                selected
                        ? R.color.ev_secondary
                        : R.color.ev_text_secondary
        );

        int textColor = ContextCompat.getColor(
                activity,
                selected
                        ? R.color.ev_secondary
                        : R.color.ev_text_primary
        );

        tabView.setCompoundDrawableTintList(
                ColorStateList.valueOf(iconColor)
        );

        tabView.setTextColor(textColor);

        tabView.setTypeface(
                Typeface.DEFAULT,
                selected
                        ? Typeface.BOLD
                        : Typeface.NORMAL
        );

        tabView.setSelected(selected);
    }

    /**
     * Enables navigation after successful session validation.
     */
    public void setNavigationEnabled(boolean enabled) {

        navigationEnabled = enabled;

        updateNavigationState();
    }

    /**
     * Resets navigation state when the host screen resumes.
     */
    public void onResume() {

        navigationInProgress = false;
        navigationEnabled = false;

        updateNavigationState();
    }

    /**
     * Updates the availability of navigation actions.
     */
    private void updateNavigationState() {

        boolean enabled = navigationEnabled
                && !navigationInProgress;

        navHome.setEnabled(
                enabled && activeTab != Tab.HOME
        );

        navStations.setEnabled(
                enabled && activeTab != Tab.STATIONS
        );

        navBookings.setEnabled(
                enabled && activeTab != Tab.BOOKINGS
        );

        navWallet.setEnabled(
                enabled && activeTab != Tab.WALLET
        );

        navProfile.setEnabled(
                enabled && activeTab != Tab.PROFILE
        );
    }

    /**
     * Opens the requested dashboard destination.
     */
    private void navigateTo(Tab destination) {

        if (!navigationEnabled
                || navigationInProgress
                || destination == activeTab
                || activity.isFinishing()
                || activity.isDestroyed()) {

            return;
        }

        Class<? extends Activity> destinationClass;

        switch (destination) {

            case HOME:
                destinationClass = HomeActivity.class;
                break;

            case STATIONS:
                destinationClass = StationListActivity.class;
                break;

            case BOOKINGS:
                destinationClass = MyBookingsActivity.class;
                break;

            case WALLET:
                destinationClass = PaymentHistoryActivity.class;
                break;

            case PROFILE:
                destinationClass = ProfileActivity.class;
                break;

            default:
                return;
        }

        navigationInProgress = true;

        updateNavigationState();

        Intent intent = new Intent(
                activity,
                destinationClass
        );

        intent.addFlags(
                Intent.FLAG_ACTIVITY_CLEAR_TOP
                        | Intent.FLAG_ACTIVITY_SINGLE_TOP
        );

        activity.startActivity(intent);

        // Keep Home as the primary dashboard destination.
        if (activeTab != Tab.HOME) {

            activity.finish();
        }
    }
}
