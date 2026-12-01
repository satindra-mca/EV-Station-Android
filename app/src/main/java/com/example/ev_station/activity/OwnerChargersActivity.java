package com.example.ev_station.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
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
import com.example.ev_station.adapter.OwnerChargerAdapter;
import com.example.ev_station.model.request.ChargerRequest;
import com.example.ev_station.model.response.ApiErrorResponse;
import com.example.ev_station.model.response.ChargerResponse;
import com.example.ev_station.repository.OwnerRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.ApiErrorParser;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Manages chargers belonging to the authenticated owner's assigned station.
 *
 * Supports listing, adding, editing and deleting chargers with full
 * loading, empty, error and session-expiry handling.
 */
public class OwnerChargersActivity extends AppCompatActivity {

    private static final String[] SUGGESTED_CHARGER_TYPES = {
            "Bharat AC-001",
            "Bharat DC-001",
            "CCS",
            "CCS-II",
            "Type II",
            "Type-II AC",
            "LEV AC Charge point",
            "LEV DC",
            "LEV DC Charge Point (IS-17017-2-6)",
            "LEV DC Charge Point (IS-17017-2-7)",
            "Combo (CCS-II+CHAdeMO)",
            "Combo (CCS-II + CHAdeMo + Type II)"
    };

    private ImageView ivOwnerChargersBack;
    private TextView tvOwnerChargerCount;
    private LinearLayout layoutOwnerChargersLoading;
    private LinearLayout layoutOwnerChargersMessage;
    private TextView tvOwnerChargersMessage;
    private MaterialButton btnOwnerChargersRetry;
    private MaterialButton btnOwnerChargersEmptyAdd;
    private RecyclerView rvOwnerChargers;
    private ExtendedFloatingActionButton fabAddCharger;

    private OwnerChargerAdapter chargerAdapter;
    private OwnerRepository ownerRepository;
    private SessionManager sessionManager;

    private Call<List<ChargerResponse>> chargersCall;
    private Call<ChargerResponse> saveChargerCall;
    private Call<Void> deleteChargerCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean mutationInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isSessionValid = false;

    public static Intent createIntent(Context context) {
        return new Intent(context, OwnerChargersActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_owner_chargers);

        sessionManager = new SessionManager(getApplicationContext());
        ownerRepository = new OwnerRepository(this);

        initializeViews();
        setupRecyclerView();
        setupListeners();
        showLoading();
    }

    private void initializeViews() {
        ivOwnerChargersBack = findViewById(R.id.ivOwnerChargersBack);
        tvOwnerChargerCount = findViewById(R.id.tvOwnerChargerCount);
        layoutOwnerChargersLoading = findViewById(R.id.layoutOwnerChargersLoading);
        layoutOwnerChargersMessage = findViewById(R.id.layoutOwnerChargersMessage);
        tvOwnerChargersMessage = findViewById(R.id.tvOwnerChargersMessage);
        btnOwnerChargersRetry = findViewById(R.id.btnOwnerChargersRetry);
        btnOwnerChargersEmptyAdd = findViewById(R.id.btnOwnerChargersEmptyAdd);
        rvOwnerChargers = findViewById(R.id.rvOwnerChargers);
        fabAddCharger = findViewById(R.id.fabAddCharger);
    }

    private void setupRecyclerView() {
        chargerAdapter = new OwnerChargerAdapter();
        chargerAdapter.setOnChargerActionListener(
                new OwnerChargerAdapter.OnChargerActionListener() {
                    @Override
                    public void onEditCharger(ChargerResponse charger) {
                        if (canMutate()) {
                            showChargerDialog(charger);
                        }
                    }

                    @Override
                    public void onDeleteCharger(ChargerResponse charger) {
                        if (canMutate()) {
                            confirmDeleteCharger(charger);
                        }
                    }
                }
        );

        rvOwnerChargers.setLayoutManager(new LinearLayoutManager(this));
        rvOwnerChargers.setAdapter(chargerAdapter);
    }

    private void setupListeners() {
        ivOwnerChargersBack.setOnClickListener(v -> finish());
        btnOwnerChargersRetry.setOnClickListener(v -> validateSessionAndLoad());
        btnOwnerChargersEmptyAdd.setOnClickListener(v -> {
            if (canMutate()) {
                showChargerDialog(null);
            }
        });
        fabAddCharger.setOnClickListener(v -> {
            if (canMutate()) {
                showChargerDialog(null);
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
        updateActionButtons();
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
                    chargerAdapter.setChargers(null);
                    showMessage(
                            getString(R.string.owner_access_denied_message),
                            false,
                            false
                    );
                    return;
                }

                isSessionValid = true;
                updateActionButtons();
                fetchChargers();
            });
        });
    }

    private void fetchChargers() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        cancelListRequest();
        requestInProgress = true;
        updateActionButtons();
        showLoading();

        chargersCall = ownerRepository.getOwnerChargers();
        chargersCall.enqueue(new Callback<List<ChargerResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<ChargerResponse>> call,
                    @NonNull Response<List<ChargerResponse>> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != chargersCall) {
                    return;
                }

                chargersCall = null;
                requestInProgress = false;
                updateActionButtons();

                if (response.isSuccessful()) {
                    handleChargersLoaded(response.body());
                } else {
                    handleLoadHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<ChargerResponse>> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != chargersCall) {
                    return;
                }

                chargersCall = null;
                requestInProgress = false;
                updateActionButtons();
                chargerAdapter.setChargers(null);
                showMessage(getNetworkErrorMessage(throwable), true, false);
            }
        });
    }

    private void handleChargersLoaded(List<ChargerResponse> chargers) {
        if (chargers == null) {
            chargerAdapter.setChargers(null);
            showMessage(
                    getString(R.string.owner_chargers_load_error),
                    true,
                    false
            );
            return;
        }

        chargerAdapter.setChargers(chargers);
        int count = chargerAdapter.getItemCount();

        if (count == 0) {
            showMessage(
                    getString(R.string.owner_chargers_empty),
                    false,
                    true
            );
            return;
        }

        showChargerList(count);
    }

    private void showChargerDialog(ChargerResponse existingCharger) {
        boolean isEdit = existingCharger != null;

        View dialogView = LayoutInflater.from(this).inflate(
                R.layout.dialog_owner_charger,
                null,
                false
        );

        TextInputLayout tilType = dialogView.findViewById(R.id.tilChargerType);
        TextInputLayout tilRating = dialogView.findViewById(R.id.tilChargerRating);
        TextInputLayout tilConnectorRating =
                dialogView.findViewById(R.id.tilConnectorRating);
        TextInputLayout tilCount = dialogView.findViewById(R.id.tilConnectorCount);

        MaterialAutoCompleteTextView actvType =
                dialogView.findViewById(R.id.actvChargerType);
        TextInputEditText etRating = dialogView.findViewById(R.id.etChargerRating);
        TextInputEditText etConnectorRating =
                dialogView.findViewById(R.id.etConnectorRating);
        TextInputEditText etCount = dialogView.findViewById(R.id.etConnectorCount);

        ArrayAdapter<String> typeAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                SUGGESTED_CHARGER_TYPES
        );
        actvType.setAdapter(typeAdapter);

        if (isEdit) {
            actvType.setText(
                    safeText(existingCharger.getChargerType()),
                    false
            );
            etRating.setText(safeText(existingCharger.getChargerRating()));
            etConnectorRating.setText(
                    safeText(existingCharger.getConnectorRating())
            );
            if (existingCharger.getNoOfConnector() != null) {
                etCount.setText(String.valueOf(existingCharger.getNoOfConnector()));
            }
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(
                        isEdit
                                ? R.string.owner_charger_edit_title
                                : R.string.owner_charger_add_title
                )
                .setView(dialogView)
                .setNegativeButton(
                        R.string.owner_charger_cancel,
                        (d, which) -> d.dismiss()
                )
                .setPositiveButton(R.string.owner_charger_save, null)
                .create();

        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    tilType.setError(null);
                    tilRating.setError(null);
                    tilConnectorRating.setError(null);
                    tilCount.setError(null);

                    String type = actvType.getText() != null
                            ? actvType.getText().toString().trim()
                            : "";
                    String rating = etRating.getText() != null
                            ? etRating.getText().toString().trim()
                            : "";
                    String connectorRating = etConnectorRating.getText() != null
                            ? etConnectorRating.getText().toString().trim()
                            : "";
                    String countText = etCount.getText() != null
                            ? etCount.getText().toString().trim()
                            : "";

                    boolean valid = true;

                    if (type.isEmpty()) {
                        tilType.setError(
                                getString(R.string.owner_charger_type_required)
                        );
                        valid = false;
                    }
                    if (rating.isEmpty()) {
                        tilRating.setError(
                                getString(R.string.owner_charger_rating_required)
                        );
                        valid = false;
                    }
                    if (connectorRating.isEmpty()) {
                        tilConnectorRating.setError(
                                getString(R.string.owner_charger_connector_rating_required)
                        );
                        valid = false;
                    }

                    int connectorCount = 0;
                    try {
                        connectorCount = Integer.parseInt(countText);
                        if (connectorCount <= 0) {
                            tilCount.setError(
                                    getString(R.string.owner_charger_count_invalid)
                            );
                            valid = false;
                        }
                    } catch (NumberFormatException ex) {
                        tilCount.setError(
                                getString(R.string.owner_charger_count_invalid)
                        );
                        valid = false;
                    }

                    if (!valid) {
                        return;
                    }

                    ChargerRequest request = new ChargerRequest(
                            type,
                            rating,
                            connectorRating,
                            connectorCount
                    );

                    dialog.dismiss();
                    if (isEdit) {
                        submitUpdateCharger(existingCharger.getId(), request);
                    } else {
                        submitCreateCharger(request);
                    }
                }));

        dialog.show();
    }

    private void submitCreateCharger(ChargerRequest request) {
        if (!canMutate()) {
            return;
        }

        mutationInProgress = true;
        updateActionButtons();

        saveChargerCall = ownerRepository.createCharger(request);
        saveChargerCall.enqueue(new Callback<ChargerResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ChargerResponse> call,
                    @NonNull Response<ChargerResponse> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveChargerCall) {
                    return;
                }

                saveChargerCall = null;
                mutationInProgress = false;
                updateActionButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.owner_charger_created));
                    fetchChargers();
                } else {
                    handleMutationHttpError(response, false);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ChargerResponse> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveChargerCall) {
                    return;
                }

                saveChargerCall = null;
                mutationInProgress = false;
                updateActionButtons();
                showToast(getNetworkErrorMessage(throwable));
            }
        });
    }

    private void submitUpdateCharger(Long chargerId, ChargerRequest request) {
        if (!canMutate() || chargerId == null || chargerId <= 0) {
            return;
        }

        mutationInProgress = true;
        updateActionButtons();

        saveChargerCall = ownerRepository.updateCharger(chargerId, request);
        saveChargerCall.enqueue(new Callback<ChargerResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ChargerResponse> call,
                    @NonNull Response<ChargerResponse> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveChargerCall) {
                    return;
                }

                saveChargerCall = null;
                mutationInProgress = false;
                updateActionButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.owner_charger_updated));
                    fetchChargers();
                } else {
                    handleMutationHttpError(response, false);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ChargerResponse> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveChargerCall) {
                    return;
                }

                saveChargerCall = null;
                mutationInProgress = false;
                updateActionButtons();
                showToast(getNetworkErrorMessage(throwable));
            }
        });
    }

    private void confirmDeleteCharger(ChargerResponse charger) {
        String label = safeText(charger.getChargerType());
        if (label.isEmpty()) {
            label = "#" + charger.getId();
        }

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.owner_charger_delete_title)
                .setMessage(
                        getString(R.string.owner_charger_delete_message, label)
                )
                .setNegativeButton(
                        R.string.owner_charger_cancel,
                        (dialog, which) -> dialog.dismiss()
                )
                .setPositiveButton(
                        R.string.owner_chargers_delete,
                        (dialog, which) -> submitDeleteCharger(charger.getId())
                )
                .show();
    }

    private void submitDeleteCharger(Long chargerId) {
        if (!canMutate() || chargerId == null || chargerId <= 0) {
            return;
        }

        mutationInProgress = true;
        updateActionButtons();

        deleteChargerCall = ownerRepository.deleteCharger(chargerId);
        deleteChargerCall.enqueue(new Callback<Void>() {
            @Override
            public void onResponse(
                    @NonNull Call<Void> call,
                    @NonNull Response<Void> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != deleteChargerCall) {
                    return;
                }

                deleteChargerCall = null;
                mutationInProgress = false;
                updateActionButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.owner_charger_deleted));
                    fetchChargers();
                } else {
                    handleMutationHttpError(response, true);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<Void> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != deleteChargerCall) {
                    return;
                }

                deleteChargerCall = null;
                mutationInProgress = false;
                updateActionButtons();
                showToast(getNetworkErrorMessage(throwable));
            }
        });
    }

    private void handleLoadHttpError(Response<?> response) {
        chargerAdapter.setChargers(null);
        int code = response.code();

        if (code == 401) {
            handleUnauthorized(true);
            return;
        }
        if (code == 403) {
            showMessage(
                    getString(R.string.owner_access_denied_message),
                    false,
                    false
            );
            return;
        }

        ApiErrorResponse apiError = ApiErrorParser.parseError(response);
        String message = ApiErrorParser.getErrorMessage(code, apiError);
        showMessage(message, true, false);
    }

    private void handleMutationHttpError(
            Response<?> response,
            boolean isDelete
    ) {
        int code = response.code();
        if (code == 401) {
            handleUnauthorized(false);
            return;
        }

        ApiErrorResponse apiError = ApiErrorParser.parseError(response);
        if (isDelete && code == 409) {
            String message = apiError != null
                    && apiError.getMessage() != null
                    && !apiError.getMessage().trim().isEmpty()
                    ? apiError.getMessage().trim()
                    : getString(R.string.owner_charger_delete_conflict);
            showToast(message);
            return;
        }

        showToast(ApiErrorParser.getErrorMessage(code, apiError));
    }

    private void handleUnauthorized(boolean updateScreenState) {
        isSessionValid = false;
        updateActionButtons();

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
                            false,
                            false
                    );
                } else {
                    isSessionValid = true;
                    updateActionButtons();
                    if (updateScreenState) {
                        showMessage(
                                getString(R.string.owner_unauthorized),
                                true,
                                false
                        );
                    } else {
                        showToast(getString(R.string.owner_unauthorized));
                    }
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
        layoutOwnerChargersLoading.setVisibility(View.VISIBLE);
        layoutOwnerChargersMessage.setVisibility(View.GONE);
        rvOwnerChargers.setVisibility(View.GONE);
        tvOwnerChargerCount.setVisibility(View.GONE);
    }

    private void showChargerList(int count) {
        layoutOwnerChargersLoading.setVisibility(View.GONE);
        layoutOwnerChargersMessage.setVisibility(View.GONE);
        rvOwnerChargers.setVisibility(View.VISIBLE);
        tvOwnerChargerCount.setVisibility(View.VISIBLE);
        tvOwnerChargerCount.setText(
                getString(R.string.owner_chargers_count, count)
        );
    }

    private void showMessage(
            String message,
            boolean showRetry,
            boolean showEmptyAdd
    ) {
        layoutOwnerChargersLoading.setVisibility(View.GONE);
        rvOwnerChargers.setVisibility(View.GONE);
        tvOwnerChargerCount.setVisibility(View.GONE);
        layoutOwnerChargersMessage.setVisibility(View.VISIBLE);

        tvOwnerChargersMessage.setText(message);
        btnOwnerChargersRetry.setVisibility(
                showRetry ? View.VISIBLE : View.GONE
        );
        btnOwnerChargersEmptyAdd.setVisibility(
                showEmptyAdd ? View.VISIBLE : View.GONE
        );
    }

    private void updateActionButtons() {
        boolean enabled = isSessionValid
                && !requestInProgress
                && !mutationInProgress;
        fabAddCharger.setEnabled(enabled);
        btnOwnerChargersEmptyAdd.setEnabled(enabled);
        if (chargerAdapter != null) {
            chargerAdapter.setActionsEnabled(enabled);
        }
    }

    private String safeText(String value) {
        return value == null ? "" : value.trim();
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
        showToast(getString(R.string.owner_session_expired));
        SessionNavigator.navigateToLogin(this);
    }

    private boolean isActivityAvailable() {
        return !isFinishing() && !isDestroyed() && !navigatingToLogin;
    }

    private void cancelListRequest() {
        if (chargersCall != null) {
            chargersCall.cancel();
            chargersCall = null;
        }
        requestInProgress = false;
    }

    private void cancelAllRequests() {
        cancelListRequest();
        if (saveChargerCall != null) {
            saveChargerCall.cancel();
            saveChargerCall = null;
        }
        if (deleteChargerCall != null) {
            deleteChargerCall.cancel();
            deleteChargerCall = null;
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
