package com.example.ev_station.utils;

import android.app.Activity;
import android.content.Context;
import android.widget.Toast;

import com.example.ev_station.R;
import com.example.ev_station.session.SessionManager;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;

/**
 * Shared session validation, 401 recovery and error-formatting
 * helpers for Admin management screens.
 */
public final class AdminHelper {

    public interface SessionCallback {
        void onSessionValid();
        void onSessionDenied();
        void onSessionExpired();
    }

    private AdminHelper() {
    }

    public static void verifyAdminSession(
            Activity activity,
            SessionManager sessionManager,
            ExecutorService executor,
            SessionCallback callback
    ) {
        executor.execute(() -> {
            boolean loggedIn = sessionManager.isLoggedIn();
            String role = loggedIn ? sessionManager.getRole() : null;

            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) {
                    return;
                }
                if (!loggedIn || role == null) {
                    callback.onSessionExpired();
                } else if (!"ADMIN".equals(role)) {
                    callback.onSessionDenied();
                } else {
                    callback.onSessionValid();
                }
            });
        });
    }

    public static String getNetworkErrorMessage(
            Context context,
            Throwable throwable
    ) {
        if (throwable instanceof SocketTimeoutException) {
            return context.getString(R.string.api_timeout_error);
        }
        if (throwable instanceof IOException) {
            return context.getString(R.string.api_network_error);
        }
        return context.getString(R.string.api_unexpected_error);
    }

    public static void redirectSessionExpired(Activity activity) {
        Toast.makeText(
                activity,
                R.string.admin_session_expired,
                Toast.LENGTH_SHORT
        ).show();
        SessionNavigator.navigateToLogin(activity);
    }

    public static String safeTrim(String value) {
        return value == null ? "" : value.trim();
    }
}
