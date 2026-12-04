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
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.example.ev_station.R;
import com.example.ev_station.model.request.ProfileUpdateRequest;
import com.example.ev_station.model.response.UserResponse;
import com.example.ev_station.repository.UserRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.ApiErrorParser;
import com.example.ev_station.utils.BottomNavigationHelper;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Displays the authenticated user's profile and permits safe updates to name and mobile number.
 */
public class ProfileActivity extends AppCompatActivity {

    private ImageView ivProfileBack;
    private ScrollView scrollProfileContent;
    private LinearLayout layoutProfileLoading;
    private LinearLayout layoutProfileError;
    private TextView tvProfileHeaderName;
    private TextView tvProfileRole;
    private TextView tvProfileEmail;
    private TextView tvProfileError;
    private TextInputEditText etProfileName;
    private TextInputEditText etProfileMobile;
    private MaterialButton btnSaveProfile;
    private MaterialButton btnProfileLogout;
    private MaterialButton btnProfileRetry;

    private BottomNavigationHelper bottomNavigationHelper;
    private SessionManager sessionManager;
    private UserRepository userRepository;

    private Call<UserResponse> profileCall;
    private Call<UserResponse> updateCall;

    private final ExecutorService sessionExecutor = Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean saveInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean profileLoaded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_profile);

        sessionManager = new SessionManager(this);
        userRepository = new UserRepository(this);

        initializeViews();
        bottomNavigationHelper = new BottomNavigationHelper(this, BottomNavigationHelper.Tab.PROFILE);
        setupListeners();
        showLoading();
    }

    @Override
    protected void onResume() {
        super.onResume();
        bottomNavigationHelper.onResume();
        if (!requestInProgress && !saveInProgress && !navigatingToLogin) {
            validateSession(!profileLoaded);
        }
    }

    @Override
    protected void onPause() {
        bottomNavigationHelper.setNavigationEnabled(false);
        super.onPause();
    }

    private void initializeViews() {
        ivProfileBack = findViewById(R.id.ivProfileBack);
        scrollProfileContent = findViewById(R.id.scrollProfileContent);
        layoutProfileLoading = findViewById(R.id.layoutProfileLoading);
        layoutProfileError = findViewById(R.id.layoutProfileError);
        tvProfileHeaderName = findViewById(R.id.tvProfileHeaderName);
        tvProfileRole = findViewById(R.id.tvProfileRole);
        tvProfileEmail = findViewById(R.id.tvProfileEmail);
        tvProfileError = findViewById(R.id.tvProfileError);
        etProfileName = findViewById(R.id.etProfileName);
        etProfileMobile = findViewById(R.id.etProfileMobile);
        btnSaveProfile = findViewById(R.id.btnSaveProfile);
        btnProfileLogout = findViewById(R.id.btnProfileLogout);
        btnProfileRetry = findViewById(R.id.btnProfileRetry);
    }

    private void setupListeners() {
        ivProfileBack.setOnClickListener(view -> finish());
        btnProfileRetry.setOnClickListener(view -> {
            if (!requestInProgress && !navigatingToLogin) {
                validateSession(true);
            }
        });
        btnSaveProfile.setOnClickListener(view -> attemptSaveProfile());
        btnProfileLogout.setOnClickListener(view -> showLogoutConfirmation());
    }

    private void validateSession(boolean loadProfile) {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }
        requestInProgress = true;
        if (loadProfile) {
            showLoading();
        }

        sessionExecutor.execute(() -> {
            boolean loggedIn = sessionManager.isLoggedIn();
            String role = loggedIn ? sessionManager.getRole() : null;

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
                    profileLoaded = false;
                    showError(getString(R.string.station_access_denied), false);
                    return;
                }

                bottomNavigationHelper.setNavigationEnabled(true);
                if (loadProfile) {
                    fetchProfile();
                }
            });
        });
    }

    private void fetchProfile() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }
        cancelRequests();
        requestInProgress = true;
        showLoading();

        profileCall = userRepository.getMyProfile();
        profileCall.enqueue(new Callback<UserResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<UserResponse> call,
                    @NonNull Response<UserResponse> response) {
                if (!isActivityAvailable() || call.isCanceled() || call != profileCall) {
                    return;
                }
                profileCall = null;
                requestInProgress = false;

                if (response.isSuccessful() && response.body() != null) {
                    profileLoaded = true;
                    bindProfile(response.body());
                    showContent();
                } else if (response.code() == 401) {
                    handleUnauthorized();
                } else {
                    String err = ApiErrorParser.getErrorMessage(
                            response.code(),
                            ApiErrorParser.parseError(response)
                    );
                    showError(TextUtils.isEmpty(err) ? getString(R.string.profile_load_error) : err, true);
                }
            }

            @Override
            public void onFailure(@NonNull Call<UserResponse> call, @NonNull Throwable throwable) {
                if (!isActivityAvailable() || call.isCanceled() || call != profileCall) {
                    return;
                }
                profileCall = null;
                requestInProgress = false;
                profileLoaded = false;

                if (throwable instanceof SocketTimeoutException) {
                    showError(getString(R.string.api_timeout_error), true);
                } else if (throwable instanceof IOException) {
                    showError(getString(R.string.api_network_error), true);
                } else {
                    showError(getString(R.string.profile_load_error), true);
                }
            }
        });
    }

    private void bindProfile(UserResponse user) {
        String name = user.getName() == null ? "" : user.getName().trim();
        String email = user.getEmail() == null ? "" : user.getEmail().trim();
        String mobile = user.getMobile() == null ? "" : user.getMobile().trim();
        String role = user.getRole() == null ? "USER" : user.getRole();

        tvProfileHeaderName.setText(name);
        tvProfileRole.setText(role);
        tvProfileEmail.setText(email);
        etProfileName.setText(name);
        etProfileMobile.setText(mobile);
    }

    private void attemptSaveProfile() {
        if (!isActivityAvailable() || saveInProgress || !profileLoaded) {
            return;
        }

        String name = etProfileName.getText() == null ? "" : etProfileName.getText().toString().trim();
        String mobile = etProfileMobile.getText() == null ? "" : etProfileMobile.getText().toString().trim();

        etProfileName.setError(null);
        etProfileMobile.setError(null);

        if (name.length() < 2 || name.length() > 100) {
            etProfileName.setError(getString(R.string.profile_name_required));
            etProfileName.requestFocus();
            return;
        }

        if (!mobile.matches("^\\d{10}$")) {
            etProfileMobile.setError(getString(R.string.profile_mobile_required));
            etProfileMobile.requestFocus();
            return;
        }

        setSavingState(true);
        updateCall = userRepository.updateMyProfile(new ProfileUpdateRequest(name, mobile));
        updateCall.enqueue(new Callback<UserResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<UserResponse> call,
                    @NonNull Response<UserResponse> response) {
                if (!isActivityAvailable() || call.isCanceled() || call != updateCall) {
                    return;
                }
                updateCall = null;
                setSavingState(false);

                if (response.isSuccessful() && response.body() != null) {
                    UserResponse updated = response.body();
                    bindProfile(updated);
                    syncSessionName(updated.getName());
                    Toast.makeText(ProfileActivity.this, R.string.profile_update_success, Toast.LENGTH_SHORT).show();
                } else if (response.code() == 401) {
                    handleUnauthorized();
                } else {
                    String err = ApiErrorParser.getErrorMessage(
                            response.code(),
                            ApiErrorParser.parseError(response)
                    );
                    Toast.makeText(
                            ProfileActivity.this,
                            TextUtils.isEmpty(err) ? getString(R.string.profile_update_error) : err,
                            Toast.LENGTH_LONG
                    ).show();
                }
            }

            @Override
            public void onFailure(@NonNull Call<UserResponse> call, @NonNull Throwable throwable) {
                if (!isActivityAvailable() || call.isCanceled() || call != updateCall) {
                    return;
                }
                updateCall = null;
                setSavingState(false);

                int msgRes = throwable instanceof SocketTimeoutException
                        ? R.string.api_timeout_error
                        : (throwable instanceof IOException
                        ? R.string.api_network_error
                        : R.string.profile_update_error);
                Toast.makeText(ProfileActivity.this, msgRes, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void syncSessionName(String updatedName) {
        if (TextUtils.isEmpty(updatedName)) {
            return;
        }
        sessionExecutor.execute(() -> {
            String token = sessionManager.getToken();
            long userId = sessionManager.getUserId();
            String email = sessionManager.getEmail();
            String role = sessionManager.getRole();
            if (token != null && userId > 0 && email != null && role != null) {
                sessionManager.saveSession(token, userId, updatedName, email, role);
            }
        });
    }

    private void showLogoutConfirmation() {
        if (!isActivityAvailable() || saveInProgress) {
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.logout_title)
                .setMessage(R.string.logout_message)
                .setNegativeButton(R.string.logout_cancel, (dialog, which) -> dialog.dismiss())
                .setPositiveButton(R.string.logout, (dialog, which) -> performLogout())
                .show();
    }

    private void performLogout() {
        if (!isActivityAvailable()) {
            return;
        }
        cancelRequests();
        btnProfileLogout.setEnabled(false);
        btnSaveProfile.setEnabled(false);
        bottomNavigationHelper.setNavigationEnabled(false);

        sessionExecutor.execute(() -> {
            boolean cleared = sessionManager.clearSession();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                if (!cleared) {
                    btnProfileLogout.setEnabled(true);
                    btnSaveProfile.setEnabled(true);
                    bottomNavigationHelper.setNavigationEnabled(true);
                    Toast.makeText(this, R.string.logout_failed, Toast.LENGTH_SHORT).show();
                    return;
                }
                navigatingToLogin = true;
                Toast.makeText(this, R.string.logout_success, Toast.LENGTH_SHORT).show();
                SessionNavigator.navigateToLogin(this);
            });
        });
    }

    private void setSavingState(boolean saving) {
        saveInProgress = saving;
        btnSaveProfile.setEnabled(!saving);
        btnSaveProfile.setText(saving ? R.string.profile_saving_button : R.string.profile_save_button);
        etProfileName.setEnabled(!saving);
        etProfileMobile.setEnabled(!saving);
        btnProfileLogout.setEnabled(!saving);
    }

    private void handleUnauthorized() {
        bottomNavigationHelper.setNavigationEnabled(false);
        requestInProgress = true;
        sessionExecutor.execute(() -> {
            boolean loggedIn = sessionManager.isLoggedIn();
            String role = loggedIn ? sessionManager.getRole() : null;
            runOnUiThread(() -> {
                if (!isActivityAvailable()) {
                    return;
                }
                requestInProgress = false;
                if (!loggedIn || role == null) {
                    navigateToLogin();
                } else if (!"USER".equals(role)) {
                    showError(getString(R.string.station_access_denied), false);
                } else {
                    showError(getString(R.string.profile_load_error), true);
                }
            });
        });
    }

    private void showLoading() {
        scrollProfileContent.setVisibility(View.GONE);
        layoutProfileError.setVisibility(View.GONE);
        layoutProfileLoading.setVisibility(View.VISIBLE);
    }

    private void showContent() {
        layoutProfileLoading.setVisibility(View.GONE);
        layoutProfileError.setVisibility(View.GONE);
        scrollProfileContent.setVisibility(View.VISIBLE);
        bottomNavigationHelper.setNavigationEnabled(true);
    }

    private void showError(String message, boolean showRetry) {
        scrollProfileContent.setVisibility(View.GONE);
        layoutProfileLoading.setVisibility(View.GONE);
        tvProfileError.setText(message);
        btnProfileRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
        layoutProfileError.setVisibility(View.VISIBLE);
    }

    private void navigateToLogin() {
        if (!isActivityAvailable()) {
            return;
        }
        navigatingToLogin = true;
        cancelRequests();
        Toast.makeText(this, R.string.station_session_expired, Toast.LENGTH_SHORT).show();
        SessionNavigator.navigateToLogin(this);
    }

    private boolean isActivityAvailable() {
        return !isFinishing() && !isDestroyed() && !navigatingToLogin;
    }

    private void cancelRequests() {
        if (profileCall != null) {
            profileCall.cancel();
            profileCall = null;
        }
        if (updateCall != null) {
            updateCall.cancel();
            updateCall = null;
        }
    }

    @Override
    protected void onDestroy() {
        cancelRequests();
        sessionExecutor.shutdownNow();
        super.onDestroy();
    }
}
