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
import com.example.ev_station.adapter.AdminOwnerAdapter;
import com.example.ev_station.model.request.OwnerCreateRequest;
import com.example.ev_station.model.response.AdminOwnerResponse;
import com.example.ev_station.model.response.ApiErrorResponse;
import com.example.ev_station.model.response.ChargingStationResponse;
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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin screen for listing and creating OWNER accounts and
 * assigning or unassigning charging stations.
 */
public class AdminOwnersActivity extends AppCompatActivity {

    private ImageView ivBack;
    private TextView tvCount;
    private LinearLayout layoutLoading;
    private LinearLayout layoutMessage;
    private TextView tvMessage;
    private MaterialButton btnRetry;
    private RecyclerView rvOwners;
    private ExtendedFloatingActionButton fabAddOwner;

    private AdminOwnerAdapter ownerAdapter;
    private AdminRepository adminRepository;
    private SessionManager sessionManager;

    private Call<List<AdminOwnerResponse>> ownersCall;
    private Call<UserResponse> createCall;
    private Call<List<ChargingStationResponse>> stationsCall;
    private Call<ResponseBody> assignCall;
    private Call<Void> unassignCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean mutationInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isSessionValid = false;

    public static Intent createIntent(Context context) {
        return new Intent(context, AdminOwnersActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_owners);

        sessionManager = new SessionManager(getApplicationContext());
        adminRepository = new AdminRepository(this);

        ivBack = findViewById(R.id.ivAdminOwnersBack);
        tvCount = findViewById(R.id.tvAdminOwnersCount);
        layoutLoading = findViewById(R.id.layoutAdminOwnersLoading);
        layoutMessage = findViewById(R.id.layoutAdminOwnersMessage);
        tvMessage = findViewById(R.id.tvAdminOwnersMessage);
        btnRetry = findViewById(R.id.btnAdminOwnersRetry);
        rvOwners = findViewById(R.id.rvAdminOwners);
        fabAddOwner = findViewById(R.id.fabAddAdminOwner);

        setupRecyclerView();
        setupListeners();
        showLoading();
    }

    private void setupRecyclerView() {
        ownerAdapter = new AdminOwnerAdapter();
        ownerAdapter.setOnOwnerActionListener(
                new AdminOwnerAdapter.OnOwnerActionListener() {
                    @Override
                    public void onAssignStation(AdminOwnerResponse owner) {
                        if (canMutate()) {
                            fetchUnassignedStationsAndShowDialog(owner);
                        }
                    }

                    @Override
                    public void onUnassignStation(AdminOwnerResponse owner) {
                        if (canMutate()) {
                            confirmUnassignStation(owner);
                        }
                    }
                }
        );
        rvOwners.setLayoutManager(new LinearLayoutManager(this));
        rvOwners.setAdapter(ownerAdapter);
    }

    private void setupListeners() {
        ivBack.setOnClickListener(v -> finish());
        btnRetry.setOnClickListener(v -> validateSessionAndLoad());
        fabAddOwner.setOnClickListener(v -> {
            if (canMutate()) {
                showCreateOwnerDialog();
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
                        fetchOwners();
                    }

                    @Override
                    public void onSessionDenied() {
                        if (!isActivityAvailable()) {
                            return;
                        }
                        ownerAdapter.setOwners(null);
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

    private void fetchOwners() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }
        cancelListRequest();
        requestInProgress = true;
        updateButtons();
        showLoading();

        ownersCall = adminRepository.getAllOwners();
        ownersCall.enqueue(new Callback<List<AdminOwnerResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<AdminOwnerResponse>> call,
                    @NonNull Response<List<AdminOwnerResponse>> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != ownersCall) {
                    return;
                }
                ownersCall = null;
                requestInProgress = false;
                updateButtons();

                if (response.isSuccessful() && response.body() != null) {
                    List<AdminOwnerResponse> owners = response.body();
                    ownerAdapter.setOwners(owners);
                    if (owners.isEmpty()) {
                        showMessage(getString(R.string.admin_owners_empty), false);
                    } else {
                        showList(owners.size());
                    }
                } else if (response.isSuccessful()) {
                    showMessage(getString(R.string.admin_owners_load_error), true);
                } else {
                    handleLoadHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<AdminOwnerResponse>> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != ownersCall) {
                    return;
                }
                ownersCall = null;
                requestInProgress = false;
                updateButtons();
                showMessage(
                        AdminHelper.getNetworkErrorMessage(
                                AdminOwnersActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void showCreateOwnerDialog() {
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
                .setTitle(R.string.admin_owners_add)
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
                    submitCreateOwner(new OwnerCreateRequest(
                            name, email, mobile, password
                    ));
                }));

        dialog.show();
    }

    private void submitCreateOwner(OwnerCreateRequest request) {
        if (!canMutate()) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        createCall = adminRepository.createOwner(request);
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
                    showToast(getString(R.string.admin_owner_created));
                    fetchOwners();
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
                        AdminOwnersActivity.this, throwable
                ));
            }
        });
    }

    private void fetchUnassignedStationsAndShowDialog(
            AdminOwnerResponse owner
    ) {
        if (!canMutate()) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        stationsCall = adminRepository.getAllStations();
        stationsCall.enqueue(new Callback<List<ChargingStationResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<ChargingStationResponse>> call,
                    @NonNull Response<List<ChargingStationResponse>> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != stationsCall) {
                    return;
                }
                stationsCall = null;
                mutationInProgress = false;
                updateButtons();

                if (!response.isSuccessful() || response.body() == null) {
                    if (!response.isSuccessful()) {
                        handleMutationHttpError(response);
                    } else {
                        showToast(getString(R.string.admin_stations_load_error));
                    }
                    return;
                }

                List<ChargingStationResponse> freeStations = new ArrayList<>();
                for (ChargingStationResponse station : response.body()) {
                    if (station != null
                            && station.getId() != null
                            && station.getOwnerId() == null) {
                        freeStations.add(station);
                    }
                }

                if (freeStations.isEmpty()) {
                    showToast(getString(R.string.admin_owner_no_free_stations));
                    return;
                }

                showAssignStationDialog(owner, freeStations);
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<ChargingStationResponse>> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != stationsCall) {
                    return;
                }
                stationsCall = null;
                mutationInProgress = false;
                updateButtons();
                showToast(AdminHelper.getNetworkErrorMessage(
                        AdminOwnersActivity.this, throwable
                ));
            }
        });
    }

    private void showAssignStationDialog(
            AdminOwnerResponse owner,
            List<ChargingStationResponse> freeStations
    ) {
        View view = LayoutInflater.from(this).inflate(
                R.layout.dialog_admin_assign_station, null, false
        );

        TextInputLayout tilStation = view.findViewById(R.id.tilAssignStation);
        MaterialAutoCompleteTextView actvStation =
                view.findViewById(R.id.actvAssignStation);

        List<String> labels = new ArrayList<>();
        Map<String, Long> stationIdByLabel = new HashMap<>();
        for (ChargingStationResponse station : freeStations) {
            String city = AdminHelper.safeTrim(station.getCityVillage());
            String name = AdminHelper.safeTrim(station.getCpoName());
            String label = name + (city.isEmpty() ? "" : " — " + city)
                    + " (#" + station.getId() + ")";
            labels.add(label);
            stationIdByLabel.put(label, station.getId());
        }

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                labels
        );
        actvStation.setAdapter(adapter);

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(getString(
                        R.string.admin_owner_assign_title,
                        AdminHelper.safeTrim(owner.getName())
                ))
                .setView(view)
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(R.string.admin_save, null)
                .create();

        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(btn -> {
                    tilStation.setError(null);
                    String chosen = actvStation.getText() != null
                            ? actvStation.getText().toString().trim() : "";
                    Long stationId = stationIdByLabel.get(chosen);
                    if (stationId == null) {
                        tilStation.setError(
                                getString(R.string.admin_owner_station_required)
                        );
                        return;
                    }
                    dialog.dismiss();
                    submitAssignStation(owner.getId(), stationId);
                }));

        dialog.show();
    }

    private void submitAssignStation(Long ownerId, Long stationId) {
        if (!canMutate() || ownerId == null || stationId == null) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        assignCall = adminRepository.assignStationToOwner(ownerId, stationId);
        assignCall.enqueue(new Callback<ResponseBody>() {
            @Override
            public void onResponse(
                    @NonNull Call<ResponseBody> call,
                    @NonNull Response<ResponseBody> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != assignCall) {
                    return;
                }
                assignCall = null;
                mutationInProgress = false;
                updateButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.admin_owner_assigned_success));
                    fetchOwners();
                } else {
                    handleMutationHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ResponseBody> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != assignCall) {
                    return;
                }
                assignCall = null;
                mutationInProgress = false;
                updateButtons();
                showToast(AdminHelper.getNetworkErrorMessage(
                        AdminOwnersActivity.this, throwable
                ));
            }
        });
    }

    private void confirmUnassignStation(AdminOwnerResponse owner) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.admin_owner_unassign_title)
                .setMessage(getString(
                        R.string.admin_owner_unassign_message,
                        AdminHelper.safeTrim(owner.getName())
                ))
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(
                        R.string.admin_owner_unassign_btn,
                        (d, w) -> submitUnassignStation(owner.getId())
                )
                .show();
    }

    private void submitUnassignStation(Long ownerId) {
        if (!canMutate() || ownerId == null || ownerId <= 0) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        unassignCall = adminRepository.unassignStationFromOwner(ownerId);
        unassignCall.enqueue(new Callback<Void>() {
            @Override
            public void onResponse(
                    @NonNull Call<Void> call,
                    @NonNull Response<Void> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != unassignCall) {
                    return;
                }
                unassignCall = null;
                mutationInProgress = false;
                updateButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.admin_owner_unassigned_success));
                    fetchOwners();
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
                        || call != unassignCall) {
                    return;
                }
                unassignCall = null;
                mutationInProgress = false;
                updateButtons();
                showToast(AdminHelper.getNetworkErrorMessage(
                        AdminOwnersActivity.this, throwable
                ));
            }
        });
    }

    private void handleLoadHttpError(Response<?> response) {
        ownerAdapter.setOwners(null);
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
        rvOwners.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
    }

    private void showList(int count) {
        layoutLoading.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.GONE);
        rvOwners.setVisibility(View.VISIBLE);
        tvCount.setVisibility(View.VISIBLE);
        tvCount.setText(getString(R.string.admin_owners_count, count));
    }

    private void showMessage(String message, boolean showRetry) {
        layoutLoading.setVisibility(View.GONE);
        rvOwners.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.VISIBLE);
        tvMessage.setText(message);
        btnRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
    }

    private void updateButtons() {
        boolean enabled = isSessionValid
                && !requestInProgress
                && !mutationInProgress;
        fabAddOwner.setEnabled(enabled);
        if (ownerAdapter != null) {
            ownerAdapter.setActionsEnabled(enabled);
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
        if (ownersCall != null) {
            ownersCall.cancel();
            ownersCall = null;
        }
        requestInProgress = false;
    }

    private void cancelAllRequests() {
        cancelListRequest();
        if (createCall != null) {
            createCall.cancel();
            createCall = null;
        }
        if (stationsCall != null) {
            stationsCall.cancel();
            stationsCall = null;
        }
        if (assignCall != null) {
            assignCall.cancel();
            assignCall = null;
        }
        if (unassignCall != null) {
            unassignCall.cancel();
            unassignCall = null;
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
