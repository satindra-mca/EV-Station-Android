package com.example.ev_station.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ev_station.R;
import com.example.ev_station.adapter.AdminUserAdapter;
import com.example.ev_station.model.request.UserCreateRequest;
import com.example.ev_station.model.response.ApiErrorResponse;
import com.example.ev_station.model.response.UserResponse;
import com.example.ev_station.repository.AdminRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.AdminHelper;
import com.example.ev_station.utils.ApiErrorParser;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin screen for listing, filtering, creating USER accounts,
 * and safely deleting eligible accounts.
 */
public class AdminUsersActivity extends AppCompatActivity {

    private static final String[] ROLE_FILTERS = {"ALL", "USER", "OWNER", "ADMIN"};

    private ImageView ivBack;
    private TextView tvCount;
    private MaterialAutoCompleteTextView actvRoleFilter;
    private LinearLayout layoutLoading;
    private LinearLayout layoutMessage;
    private TextView tvMessage;
    private MaterialButton btnRetry;
    private RecyclerView rvUsers;
    private ExtendedFloatingActionButton fabAddUser;

    private AdminUserAdapter userAdapter;
    private AdminRepository adminRepository;
    private SessionManager sessionManager;

    private final List<UserResponse> allUsers = new ArrayList<>();
    private String selectedRoleFilter = "ALL";

    private Call<List<UserResponse>> usersCall;
    private Call<UserResponse> createCall;
    private Call<Void> deleteCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean mutationInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isSessionValid = false;

    public static Intent createIntent(Context context) {
        return new Intent(context, AdminUsersActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_users);

        sessionManager = new SessionManager(getApplicationContext());
        adminRepository = new AdminRepository(this);

        ivBack = findViewById(R.id.ivAdminUsersBack);
        tvCount = findViewById(R.id.tvAdminUsersCount);
        actvRoleFilter = findViewById(R.id.actvAdminUserRoleFilter);
        layoutLoading = findViewById(R.id.layoutAdminUsersLoading);
        layoutMessage = findViewById(R.id.layoutAdminUsersMessage);
        tvMessage = findViewById(R.id.tvAdminUsersMessage);
        btnRetry = findViewById(R.id.btnAdminUsersRetry);
        rvUsers = findViewById(R.id.rvAdminUsers);
        fabAddUser = findViewById(R.id.fabAddAdminUser);

        setupFilter();
        setupRecyclerView();
        setupListeners();
        showLoading();
    }

    private void setupFilter() {
        ArrayAdapter<String> filterAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                ROLE_FILTERS
        );
        actvRoleFilter.setAdapter(filterAdapter);
        actvRoleFilter.setText(selectedRoleFilter, false);
        actvRoleFilter.setOnItemClickListener((parent, view, position, id) -> {
            selectedRoleFilter = ROLE_FILTERS[position];
            applyFilter();
        });
    }

    private void setupRecyclerView() {
        userAdapter = new AdminUserAdapter();
        userAdapter.setOnDeleteUserListener(user -> {
            if (canMutate()) {
                confirmDeleteUser(user);
            }
        });
        rvUsers.setLayoutManager(new LinearLayoutManager(this));
        rvUsers.setAdapter(userAdapter);
    }

    private void setupListeners() {
        ivBack.setOnClickListener(v -> finish());
        btnRetry.setOnClickListener(v -> validateSessionAndLoad());
        fabAddUser.setOnClickListener(v -> {
            if (canMutate()) {
                showCreateUserDialog();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!requestInProgress && !mutationInProgress && !navigatingToLogin) {
            validateSessionAndLoad();
        }
    }

    private boolean canMutate() {
        return isActivityAvailable()
                && isSessionValid
                && !requestInProgress
                && !mutationInProgress;
    }

    private void validateSessionAndLoad() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }
        isSessionValid = false;
        updateButtons();
        showLoading();

        AdminHelper.verifyAdminSession(
                this,
                sessionManager,
                sessionExecutor,
                new AdminHelper.SessionCallback() {
                    @Override
                    public void onSessionValid() {
                        if (!isActivityAvailable()) {
                            return;
                        }
                        isSessionValid = true;
                        updateButtons();
                        fetchUsers();
                    }

                    @Override
                    public void onSessionDenied() {
                        if (!isActivityAvailable()) {
                            return;
                        }
                        userAdapter.setUsers(null);
                        showMessage(
                                getString(R.string.admin_access_denied_message),
                                false
                        );
                    }

                    @Override
                    public void onSessionExpired() {
                        navigateToLoginExpired();
                    }
                }
        );
    }

    private void fetchUsers() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }
        cancelListRequest();
        requestInProgress = true;
        updateButtons();
        showLoading();

        usersCall = adminRepository.getAllUsers();
        usersCall.enqueue(new Callback<List<UserResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<UserResponse>> call,
                    @NonNull Response<List<UserResponse>> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != usersCall) {
                    return;
                }
                usersCall = null;
                requestInProgress = false;
                updateButtons();

                if (response.isSuccessful() && response.body() != null) {
                    allUsers.clear();
                    allUsers.addAll(response.body());
                    applyFilter();
                } else if (response.isSuccessful()) {
                    showMessage(getString(R.string.admin_users_load_error), true);
                } else {
                    handleLoadHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<UserResponse>> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != usersCall) {
                    return;
                }
                usersCall = null;
                requestInProgress = false;
                updateButtons();
                showMessage(
                        AdminHelper.getNetworkErrorMessage(
                                AdminUsersActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void applyFilter() {
        List<UserResponse> filtered = new ArrayList<>();
        for (UserResponse user : allUsers) {
            if (user == null) {
                continue;
            }
            String role = AdminHelper.safeTrim(user.getRole())
                    .toUpperCase(Locale.ROOT);
            if ("ALL".equals(selectedRoleFilter)
                    || selectedRoleFilter.equals(role)) {
                filtered.add(user);
            }
        }
        userAdapter.setUsers(filtered);
        if (filtered.isEmpty()) {
            showMessage(getString(R.string.admin_users_empty), false);
        } else {
            showList(filtered.size());
        }
    }

    private void showCreateUserDialog() {
        View view = LayoutInflater.from(this).inflate(
                R.layout.dialog_admin_account, null, false
        );

        TextInputLayout tilName = view.findViewById(R.id.tilAccountName);
        TextInputLayout tilEmail = view.findViewById(R.id.tilAccountEmail);
        TextInputLayout tilMobile = view.findViewById(R.id.tilAccountMobile);
        TextInputLayout tilPassword = view.findViewById(R.id.tilAccountPassword);

        TextInputEditText etName = view.findViewById(R.id.etAccountName);
        TextInputEditText etEmail = view.findViewById(R.id.etAccountEmail);
        TextInputEditText etMobile = view.findViewById(R.id.etAccountMobile);
        TextInputEditText etPassword = view.findViewById(R.id.etAccountPassword);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.admin_users_add)
                .setView(view)
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(R.string.admin_save, null)
                .create();

        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(btn -> {
                    tilName.setError(null);
                    tilEmail.setError(null);
                    tilMobile.setError(null);
                    tilPassword.setError(null);

                    String name = etName.getText() != null
                            ? etName.getText().toString().trim() : "";
                    String email = etEmail.getText() != null
                            ? etEmail.getText().toString().trim() : "";
                    String mobile = etMobile.getText() != null
                            ? etMobile.getText().toString().trim() : "";
                    String password = etPassword.getText() != null
                            ? etPassword.getText().toString() : "";

                    boolean valid = true;
                    if (name.isEmpty()) {
                        tilName.setError(getString(R.string.auth_name_required));
                        valid = false;
                    }
                    if (email.isEmpty()) {
                        tilEmail.setError(getString(R.string.auth_email_required));
                        valid = false;
                    } else if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                        tilEmail.setError(getString(R.string.auth_email_invalid));
                        valid = false;
                    }
                    if (mobile.isEmpty()) {
                        tilMobile.setError(getString(R.string.auth_mobile_required));
                        valid = false;
                    } else if (!mobile.matches("\\d{10}")) {
                        tilMobile.setError(getString(R.string.auth_mobile_invalid));
                        valid = false;
                    }
                    if (password.isEmpty()) {
                        tilPassword.setError(getString(R.string.auth_password_required));
                        valid = false;
                    } else if (password.length() < 6) {
                        tilPassword.setError(
                                getString(R.string.auth_password_min_length)
                        );
                        valid = false;
                    }

                    if (!valid) {
                        return;
                    }

                    dialog.dismiss();
                    submitCreateUser(new UserCreateRequest(
                            name, email, password, mobile
                    ));
                }));

        dialog.show();
    }

    private void submitCreateUser(UserCreateRequest request) {
        if (!canMutate()) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        createCall = adminRepository.createUser(request);
        createCall.enqueue(new Callback<UserResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<UserResponse> call,
                    @NonNull Response<UserResponse> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != createCall) {
                    return;
                }
                createCall = null;
                mutationInProgress = false;
                updateButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.admin_user_created));
                    fetchUsers();
                } else {
                    handleMutationHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<UserResponse> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != createCall) {
                    return;
                }
                createCall = null;
                mutationInProgress = false;
                updateButtons();
                showToast(AdminHelper.getNetworkErrorMessage(
                        AdminUsersActivity.this, throwable
                ));
            }
        });
    }

    private void confirmDeleteUser(UserResponse user) {
        String name = AdminHelper.safeTrim(user.getName());
        String role = AdminHelper.safeTrim(user.getRole());

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.admin_user_delete_title)
                .setMessage(getString(
                        R.string.admin_user_delete_message, name, role
                ))
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(
                        R.string.admin_delete,
                        (d, w) -> submitDeleteUser(user.getId())
                )
                .show();
    }

    private void submitDeleteUser(Long userId) {
        if (!canMutate() || userId == null || userId <= 0) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        deleteCall = adminRepository.deleteUser(userId);
        deleteCall.enqueue(new Callback<Void>() {
            @Override
            public void onResponse(
                    @NonNull Call<Void> call,
                    @NonNull Response<Void> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != deleteCall) {
                    return;
                }
                deleteCall = null;
                mutationInProgress = false;
                updateButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.admin_user_deleted));
                    fetchUsers();
                } else {
                    handleMutationHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<Void> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != deleteCall) {
                    return;
                }
                deleteCall = null;
                mutationInProgress = false;
                updateButtons();
                showToast(AdminHelper.getNetworkErrorMessage(
                        AdminUsersActivity.this, throwable
                ));
            }
        });
    }

    private void handleLoadHttpError(Response<?> response) {
        userAdapter.setUsers(null);
        int code = response.code();
        if (code == 401) {
            handleUnauthorized(true);
            return;
        }
        if (code == 403) {
            showMessage(getString(R.string.admin_access_denied_message), false);
            return;
        }
        ApiErrorResponse error = ApiErrorParser.parseError(response);
        showMessage(ApiErrorParser.getErrorMessage(code, error), true);
    }

    private void handleMutationHttpError(Response<?> response) {
        if (response.code() == 401) {
            handleUnauthorized(false);
            return;
        }
        ApiErrorResponse error = ApiErrorParser.parseError(response);
        showToast(ApiErrorParser.getErrorMessage(response.code(), error));
    }

    private void handleUnauthorized(boolean updateScreen) {
        isSessionValid = false;
        updateButtons();
        AdminHelper.verifyAdminSession(
                this,
                sessionManager,
                sessionExecutor,
                new AdminHelper.SessionCallback() {
                    @Override
                    public void onSessionValid() {
                        if (!isActivityAvailable()) {
                            return;
                        }
                        isSessionValid = true;
                        updateButtons();
                        if (updateScreen) {
                            showMessage(
                                    getString(R.string.admin_unauthorized),
                                    true
                            );
                        } else {
                            showToast(getString(R.string.admin_unauthorized));
                        }
                    }

                    @Override
                    public void onSessionDenied() {
                        if (!isActivityAvailable()) {
                            return;
                        }
                        showMessage(
                                getString(R.string.admin_access_denied_message),
                                false
                        );
                    }

                    @Override
                    public void onSessionExpired() {
                        navigateToLoginExpired();
                    }
                }
        );
    }

    private void showLoading() {
        layoutLoading.setVisibility(View.VISIBLE);
        layoutMessage.setVisibility(View.GONE);
        rvUsers.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
    }

    private void showList(int count) {
        layoutLoading.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.GONE);
        rvUsers.setVisibility(View.VISIBLE);
        tvCount.setVisibility(View.VISIBLE);
        tvCount.setText(getString(R.string.admin_users_count, count));
    }

    private void showMessage(String message, boolean showRetry) {
        layoutLoading.setVisibility(View.GONE);
        rvUsers.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.VISIBLE);
        tvMessage.setText(message);
        btnRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
    }

    private void updateButtons() {
        boolean enabled = isSessionValid
                && !requestInProgress
                && !mutationInProgress;
        fabAddUser.setEnabled(enabled);
        if (userAdapter != null) {
            userAdapter.setActionsEnabled(enabled);
        }
    }

    private void showToast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void navigateToLoginExpired() {
        if (!isActivityAvailable()) {
            return;
        }
        navigatingToLogin = true;
        isSessionValid = false;
        cancelAllRequests();
        AdminHelper.redirectSessionExpired(this);
    }

    private boolean isActivityAvailable() {
        return !isFinishing() && !isDestroyed() && !navigatingToLogin;
    }

    private void cancelListRequest() {
        if (usersCall != null) {
            usersCall.cancel();
            usersCall = null;
        }
        requestInProgress = false;
    }

    private void cancelAllRequests() {
        cancelListRequest();
        if (createCall != null) {
            createCall.cancel();
            createCall = null;
        }
        if (deleteCall != null) {
            deleteCall.cancel();
            deleteCall = null;
        }
        mutationInProgress = false;
    }

    @Override
    protected void onDestroy() {
        cancelAllRequests();
        sessionExecutor.shutdownNow();
        super.onDestroy();
    }
}
