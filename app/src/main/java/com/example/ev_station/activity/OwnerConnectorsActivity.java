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
import com.example.ev_station.adapter.OwnerConnectorAdapter;
import com.example.ev_station.model.request.ConnectorRequest;
import com.example.ev_station.model.response.ApiErrorResponse;
import com.example.ev_station.model.response.ChargerResponse;
import com.example.ev_station.model.response.ConnectorResponse;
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
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Manages connectors belonging to the authenticated owner's station chargers.
 *
 * Supports filtering by charger, adding, editing, and deleting connectors
 * with duplicate connector-number checks and 409/401/network handling.
 */
public class OwnerConnectorsActivity extends AppCompatActivity {

    private static final String[] CONNECTOR_STATUSES = {
            "AVAILABLE",
            "OCCUPIED",
            "MAINTENANCE",
            "INACTIVE"
    };

    private ImageView ivOwnerConnectorsBack;
    private TextView tvOwnerConnectorCount;
    private LinearLayout layoutConnectorFilter;
    private MaterialAutoCompleteTextView actvFilterCharger;
    private LinearLayout layoutOwnerConnectorsLoading;
    private LinearLayout layoutOwnerConnectorsMessage;
    private TextView tvOwnerConnectorsMessage;
    private MaterialButton btnOwnerConnectorsRetry;
    private MaterialButton btnOwnerConnectorsEmptyAdd;
    private RecyclerView rvOwnerConnectors;
    private ExtendedFloatingActionButton fabAddConnector;

    private OwnerConnectorAdapter connectorAdapter;
    private OwnerRepository ownerRepository;
    private SessionManager sessionManager;

    private final List<ChargerResponse> ownerChargers = new ArrayList<>();
    private final Map<Long, ChargerResponse> chargerMap = new HashMap<>();
    private final List<ConnectorResponse> allConnectors = new ArrayList<>();
    private Long selectedFilterChargerId = null;

    private Call<List<ChargerResponse>> chargersCall;
    private Call<List<ConnectorResponse>> connectorsCall;
    private Call<ConnectorResponse> saveConnectorCall;
    private Call<Void> deleteConnectorCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean mutationInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isSessionValid = false;

    public static Intent createIntent(Context context) {
        return new Intent(context, OwnerConnectorsActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_owner_connectors);

        sessionManager = new SessionManager(getApplicationContext());
        ownerRepository = new OwnerRepository(this);

        initializeViews();
        setupRecyclerView();
        setupListeners();
        showLoading();
    }

    private void initializeViews() {
        ivOwnerConnectorsBack = findViewById(R.id.ivOwnerConnectorsBack);
        tvOwnerConnectorCount = findViewById(R.id.tvOwnerConnectorCount);
        layoutConnectorFilter = findViewById(R.id.layoutConnectorFilter);
        actvFilterCharger = findViewById(R.id.actvFilterCharger);
        layoutOwnerConnectorsLoading = findViewById(R.id.layoutOwnerConnectorsLoading);
        layoutOwnerConnectorsMessage = findViewById(R.id.layoutOwnerConnectorsMessage);
        tvOwnerConnectorsMessage = findViewById(R.id.tvOwnerConnectorsMessage);
        btnOwnerConnectorsRetry = findViewById(R.id.btnOwnerConnectorsRetry);
        btnOwnerConnectorsEmptyAdd = findViewById(R.id.btnOwnerConnectorsEmptyAdd);
        rvOwnerConnectors = findViewById(R.id.rvOwnerConnectors);
        fabAddConnector = findViewById(R.id.fabAddConnector);
    }

    private void setupRecyclerView() {
        connectorAdapter = new OwnerConnectorAdapter();
        connectorAdapter.setOnConnectorActionListener(
                new OwnerConnectorAdapter.OnConnectorActionListener() {
                    @Override
                    public void onEditConnector(ConnectorResponse connector) {
                        if (canMutate()) {
                            showConnectorDialog(connector);
                        }
                    }

                    @Override
                    public void onDeleteConnector(ConnectorResponse connector) {
                        if (canMutate()) {
                            confirmDeleteConnector(connector);
                        }
                    }
                }
        );

        rvOwnerConnectors.setLayoutManager(new LinearLayoutManager(this));
        rvOwnerConnectors.setAdapter(connectorAdapter);
    }

    private void setupListeners() {
        ivOwnerConnectorsBack.setOnClickListener(v -> finish());
        btnOwnerConnectorsRetry.setOnClickListener(v -> validateSessionAndLoad());
        btnOwnerConnectorsEmptyAdd.setOnClickListener(v -> openAddDialogIfReady());
        fabAddConnector.setOnClickListener(v -> openAddDialogIfReady());
    }

    private void openAddDialogIfReady() {
        if (!canMutate()) {
            return;
        }
        if (ownerChargers.isEmpty()) {
            showToast(getString(R.string.owner_connectors_no_chargers));
            return;
        }
        showConnectorDialog(null);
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
                    connectorAdapter.setData(null, null);
                    showMessage(
                            getString(R.string.owner_access_denied_message),
                            false,
                            false
                    );
                    return;
                }

                isSessionValid = true;
                updateActionButtons();
                fetchChargersThenConnectors();
            });
        });
    }

    private void fetchChargersThenConnectors() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        cancelLoadRequests();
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

                if (!response.isSuccessful() || response.body() == null) {
                    requestInProgress = false;
                    updateActionButtons();
                    if (response.isSuccessful()) {
                        showMessage(
                                getString(R.string.owner_connectors_load_error),
                                true,
                                false
                        );
                    } else {
                        handleLoadHttpError(response);
                    }
                    return;
                }

                storeChargers(response.body());
                if (ownerChargers.isEmpty()) {
                    requestInProgress = false;
                    allConnectors.clear();
                    connectorAdapter.setData(null, chargerMap);
                    layoutConnectorFilter.setVisibility(View.GONE);
                    updateActionButtons();
                    showMessage(
                            getString(R.string.owner_connectors_no_chargers),
                            false,
                            false
                    );
                    return;
                }

                setupFilterDropdown();
                fetchConnectors();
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
                showMessage(getNetworkErrorMessage(throwable), true, false);
            }
        });
    }

    private void fetchConnectors() {
        if (!isActivityAvailable()) {
            requestInProgress = false;
            return;
        }

        connectorsCall = ownerRepository.getOwnerConnectors();
        connectorsCall.enqueue(new Callback<List<ConnectorResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<ConnectorResponse>> call,
                    @NonNull Response<List<ConnectorResponse>> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != connectorsCall) {
                    return;
                }
                connectorsCall = null;
                requestInProgress = false;
                updateActionButtons();

                if (!response.isSuccessful() || response.body() == null) {
                    if (response.isSuccessful()) {
                        showMessage(
                                getString(R.string.owner_connectors_load_error),
                                true,
                                false
                        );
                    } else {
                        handleLoadHttpError(response);
                    }
                    return;
                }

                allConnectors.clear();
                for (ConnectorResponse connector : response.body()) {
                    if (connector != null) {
                        allConnectors.add(connector);
                    }
                }
                applyChargerFilter();
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<ConnectorResponse>> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != connectorsCall) {
                    return;
                }
                connectorsCall = null;
                requestInProgress = false;
                updateActionButtons();
                showMessage(getNetworkErrorMessage(throwable), true, false);
            }
        });
    }

    private void storeChargers(List<ChargerResponse> chargers) {
        ownerChargers.clear();
        chargerMap.clear();
        for (ChargerResponse charger : chargers) {
            if (charger != null && charger.getId() != null) {
                ownerChargers.add(charger);
                chargerMap.put(charger.getId(), charger);
            }
        }
        if (selectedFilterChargerId != null
                && !chargerMap.containsKey(selectedFilterChargerId)) {
            selectedFilterChargerId = null;
        }
    }

    private void setupFilterDropdown() {
        layoutConnectorFilter.setVisibility(View.VISIBLE);

        List<String> labels = new ArrayList<>();
        labels.add(getString(R.string.owner_connectors_filter_all));
        int selectedIndex = 0;

        for (int i = 0; i < ownerChargers.size(); i++) {
            ChargerResponse charger = ownerChargers.get(i);
            labels.add(formatChargerOption(charger));
            if (selectedFilterChargerId != null
                    && selectedFilterChargerId.equals(charger.getId())) {
                selectedIndex = i + 1;
            }
        }

        ArrayAdapter<String> filterAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                labels
        );
        actvFilterCharger.setAdapter(filterAdapter);
        actvFilterCharger.setText(labels.get(selectedIndex), false);

        actvFilterCharger.setOnItemClickListener((parent, view, position, id) -> {
            if (position == 0) {
                selectedFilterChargerId = null;
            } else if (position - 1 < ownerChargers.size()) {
                selectedFilterChargerId = ownerChargers.get(position - 1).getId();
            }
            applyChargerFilter();
        });
    }

    private void applyChargerFilter() {
        List<ConnectorResponse> filtered = new ArrayList<>();
        for (ConnectorResponse connector : allConnectors) {
            if (selectedFilterChargerId == null
                    || selectedFilterChargerId.equals(connector.getChargerId())) {
                filtered.add(connector);
            }
        }

        connectorAdapter.setData(filtered, chargerMap);

        if (filtered.isEmpty()) {
            showMessage(
                    getString(R.string.owner_connectors_empty),
                    false,
                    true
            );
        } else {
            showConnectorList(filtered.size());
        }
    }

    private void showConnectorDialog(ConnectorResponse existingConnector) {
        if (ownerChargers.isEmpty()) {
            showToast(getString(R.string.owner_connectors_no_chargers));
            return;
        }

        boolean isEdit = existingConnector != null;

        View dialogView = LayoutInflater.from(this).inflate(
                R.layout.dialog_owner_connector,
                null,
                false
        );

        TextInputLayout tilCharger =
                dialogView.findViewById(R.id.tilConnectorCharger);
        TextInputLayout tilNumber =
                dialogView.findViewById(R.id.tilConnectorNumber);
        TextInputLayout tilStatus =
                dialogView.findViewById(R.id.tilConnectorStatus);

        MaterialAutoCompleteTextView actvCharger =
                dialogView.findViewById(R.id.actvConnectorCharger);
        TextInputEditText etNumber =
                dialogView.findViewById(R.id.etConnectorNumber);
        MaterialAutoCompleteTextView actvStatus =
                dialogView.findViewById(R.id.actvConnectorStatus);

        List<String> chargerLabels = new ArrayList<>();
        int initialChargerIndex = 0;
        Long preselectedChargerId = isEdit
                ? existingConnector.getChargerId()
                : selectedFilterChargerId;

        for (int i = 0; i < ownerChargers.size(); i++) {
            ChargerResponse charger = ownerChargers.get(i);
            chargerLabels.add(formatChargerOption(charger));
            if (preselectedChargerId != null
                    && preselectedChargerId.equals(charger.getId())) {
                initialChargerIndex = i;
            }
        }

        final int[] selectedChargerIndex = {initialChargerIndex};

        ArrayAdapter<String> chargerDropdownAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                chargerLabels
        );
        actvCharger.setAdapter(chargerDropdownAdapter);
        actvCharger.setText(chargerLabels.get(initialChargerIndex), false);
        actvCharger.setOnItemClickListener(
                (parent, view, position, id) -> selectedChargerIndex[0] = position
        );

        ArrayAdapter<String> statusAdapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                CONNECTOR_STATUSES
        );
        actvStatus.setAdapter(statusAdapter);

        if (isEdit) {
            if (existingConnector.getConnectorNumber() != null) {
                etNumber.setText(
                        String.valueOf(existingConnector.getConnectorNumber())
                );
            }
            String existingStatus = existingConnector.getStatus() == null
                    ? CONNECTOR_STATUSES[0]
                    : existingConnector.getStatus().trim().toUpperCase(Locale.ROOT);
            actvStatus.setText(existingStatus, false);
        } else {
            actvStatus.setText(CONNECTOR_STATUSES[0], false);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(
                        isEdit
                                ? R.string.owner_connector_edit_title
                                : R.string.owner_connector_add_title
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
                    tilCharger.setError(null);
                    tilNumber.setError(null);
                    tilStatus.setError(null);

                    boolean valid = true;

                    Long chargerId = null;
                    if (selectedChargerIndex[0] >= 0
                            && selectedChargerIndex[0] < ownerChargers.size()) {
                        chargerId = ownerChargers
                                .get(selectedChargerIndex[0])
                                .getId();
                    }
                    if (chargerId == null || chargerId <= 0) {
                        tilCharger.setError(
                                getString(R.string.owner_connector_charger_required)
                        );
                        valid = false;
                    }

                    String numberText = etNumber.getText() != null
                            ? etNumber.getText().toString().trim()
                            : "";
                    int connectorNumber = 0;
                    try {
                        connectorNumber = Integer.parseInt(numberText);
                        if (connectorNumber <= 0) {
                            tilNumber.setError(
                                    getString(R.string.owner_connector_number_invalid)
                            );
                            valid = false;
                        }
                    } catch (NumberFormatException ex) {
                        tilNumber.setError(
                                getString(R.string.owner_connector_number_invalid)
                        );
                        valid = false;
                    }

                    String status = actvStatus.getText() != null
                            ? actvStatus.getText().toString().trim()
                            : "";
                    if (status.isEmpty()) {
                        tilStatus.setError(
                                getString(R.string.owner_connector_status_required)
                        );
                        valid = false;
                    }

                    Long excludeConnectorId = isEdit
                            ? existingConnector.getId()
                            : null;
                    if (valid && isDuplicateConnectorNumber(
                            chargerId,
                            connectorNumber,
                            excludeConnectorId)) {
                        tilNumber.setError(
                                getString(R.string.owner_connector_number_duplicate)
                        );
                        valid = false;
                    }

                    if (!valid) {
                        return;
                    }

                    ConnectorRequest request = new ConnectorRequest(
                            connectorNumber,
                            status,
                            chargerId
                    );

                    dialog.dismiss();
                    if (isEdit) {
                        submitUpdateConnector(existingConnector.getId(), request);
                    } else {
                        submitCreateConnector(request);
                    }
                }));

        dialog.show();
    }

    private boolean isDuplicateConnectorNumber(
            Long chargerId,
            int connectorNumber,
            Long excludeConnectorId
    ) {
        if (chargerId == null) {
            return false;
        }
        for (ConnectorResponse existing : allConnectors) {
            if (existing.getId() != null
                    && existing.getId().equals(excludeConnectorId)) {
                continue;
            }
            if (chargerId.equals(existing.getChargerId())
                    && existing.getConnectorNumber() != null
                    && existing.getConnectorNumber() == connectorNumber) {
                return true;
            }
        }
        return false;
    }

    private void submitCreateConnector(ConnectorRequest request) {
        if (!canMutate()) {
            return;
        }

        mutationInProgress = true;
        updateActionButtons();

        saveConnectorCall = ownerRepository.createConnector(request);
        saveConnectorCall.enqueue(new Callback<ConnectorResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ConnectorResponse> call,
                    @NonNull Response<ConnectorResponse> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveConnectorCall) {
                    return;
                }
                saveConnectorCall = null;
                mutationInProgress = false;
                updateActionButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.owner_connector_created));
                    fetchChargersThenConnectors();
                } else {
                    handleMutationHttpError(response, false);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ConnectorResponse> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveConnectorCall) {
                    return;
                }
                saveConnectorCall = null;
                mutationInProgress = false;
                updateActionButtons();
                showToast(getNetworkErrorMessage(throwable));
            }
        });
    }

    private void submitUpdateConnector(
            Long connectorId,
            ConnectorRequest request
    ) {
        if (!canMutate() || connectorId == null || connectorId <= 0) {
            return;
        }

        mutationInProgress = true;
        updateActionButtons();

        saveConnectorCall = ownerRepository.updateConnector(connectorId, request);
        saveConnectorCall.enqueue(new Callback<ConnectorResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ConnectorResponse> call,
                    @NonNull Response<ConnectorResponse> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveConnectorCall) {
                    return;
                }
                saveConnectorCall = null;
                mutationInProgress = false;
                updateActionButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.owner_connector_updated));
                    fetchChargersThenConnectors();
                } else {
                    handleMutationHttpError(response, false);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ConnectorResponse> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveConnectorCall) {
                    return;
                }
                saveConnectorCall = null;
                mutationInProgress = false;
                updateActionButtons();
                showToast(getNetworkErrorMessage(throwable));
            }
        });
    }

    private void confirmDeleteConnector(ConnectorResponse connector) {
        int number = connector.getConnectorNumber() != null
                ? connector.getConnectorNumber()
                : 0;

        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.owner_connector_delete_title)
                .setMessage(
                        getString(R.string.owner_connector_delete_message, number)
                )
                .setNegativeButton(
                        R.string.owner_charger_cancel,
                        (dialog, which) -> dialog.dismiss()
                )
                .setPositiveButton(
                        R.string.owner_chargers_delete,
                        (dialog, which) -> submitDeleteConnector(connector.getId())
                )
                .show();
    }

    private void submitDeleteConnector(Long connectorId) {
        if (!canMutate() || connectorId == null || connectorId <= 0) {
            return;
        }

        mutationInProgress = true;
        updateActionButtons();

        deleteConnectorCall = ownerRepository.deleteConnector(connectorId);
        deleteConnectorCall.enqueue(new Callback<Void>() {
            @Override
            public void onResponse(
                    @NonNull Call<Void> call,
                    @NonNull Response<Void> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != deleteConnectorCall) {
                    return;
                }
                deleteConnectorCall = null;
                mutationInProgress = false;
                updateActionButtons();

                if (response.isSuccessful()) {
                    showToast(getString(R.string.owner_connector_deleted));
                    fetchChargersThenConnectors();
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
                        || call != deleteConnectorCall) {
                    return;
                }
                deleteConnectorCall = null;
                mutationInProgress = false;
                updateActionButtons();
                showToast(getNetworkErrorMessage(throwable));
            }
        });
    }

    private String formatChargerOption(ChargerResponse charger) {
        String type = charger.getChargerType() == null
                || charger.getChargerType().trim().isEmpty()
                ? getString(R.string.station_details_unknown)
                : charger.getChargerType().trim();
        return getString(
                R.string.owner_connector_charger_label,
                type,
                charger.getId()
        );
    }

    private void handleLoadHttpError(Response<?> response) {
        connectorAdapter.setData(null, chargerMap);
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
        showMessage(
                ApiErrorParser.getErrorMessage(code, apiError),
                true,
                false
        );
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
                    : getString(R.string.owner_connector_delete_conflict);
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
        layoutOwnerConnectorsLoading.setVisibility(View.VISIBLE);
        layoutOwnerConnectorsMessage.setVisibility(View.GONE);
        rvOwnerConnectors.setVisibility(View.GONE);
        tvOwnerConnectorCount.setVisibility(View.GONE);
    }

    private void showConnectorList(int count) {
        layoutOwnerConnectorsLoading.setVisibility(View.GONE);
        layoutOwnerConnectorsMessage.setVisibility(View.GONE);
        rvOwnerConnectors.setVisibility(View.VISIBLE);
        tvOwnerConnectorCount.setVisibility(View.VISIBLE);
        tvOwnerConnectorCount.setText(
                getString(R.string.owner_connectors_count, count)
        );
    }

    private void showMessage(
            String message,
            boolean showRetry,
            boolean showEmptyAdd
    ) {
        layoutOwnerConnectorsLoading.setVisibility(View.GONE);
        rvOwnerConnectors.setVisibility(View.GONE);
        tvOwnerConnectorCount.setVisibility(View.GONE);
        layoutOwnerConnectorsMessage.setVisibility(View.VISIBLE);

        tvOwnerConnectorsMessage.setText(message);
        btnOwnerConnectorsRetry.setVisibility(
                showRetry ? View.VISIBLE : View.GONE
        );
        btnOwnerConnectorsEmptyAdd.setVisibility(
                showEmptyAdd && !ownerChargers.isEmpty() ? View.VISIBLE : View.GONE
        );
    }

    private void updateActionButtons() {
        boolean enabled = isSessionValid
                && !requestInProgress
                && !mutationInProgress
                && !ownerChargers.isEmpty();
        fabAddConnector.setEnabled(enabled);
        btnOwnerConnectorsEmptyAdd.setEnabled(enabled);
        if (connectorAdapter != null) {
            connectorAdapter.setActionsEnabled(
                    isSessionValid && !requestInProgress && !mutationInProgress
            );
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
        showToast(getString(R.string.owner_session_expired));
        SessionNavigator.navigateToLogin(this);
    }

    private boolean isActivityAvailable() {
        return !isFinishing() && !isDestroyed() && !navigatingToLogin;
    }

    private void cancelLoadRequests() {
        if (chargersCall != null) {
            chargersCall.cancel();
            chargersCall = null;
        }
        if (connectorsCall != null) {
            connectorsCall.cancel();
            connectorsCall = null;
        }
        requestInProgress = false;
    }

    private void cancelAllRequests() {
        cancelLoadRequests();
        if (saveConnectorCall != null) {
            saveConnectorCall.cancel();
            saveConnectorCall = null;
        }
        if (deleteConnectorCall != null) {
            deleteConnectorCall.cancel();
            deleteConnectorCall = null;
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
