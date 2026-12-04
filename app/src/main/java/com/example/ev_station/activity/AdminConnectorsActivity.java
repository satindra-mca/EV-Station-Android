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
import com.example.ev_station.model.response.ChargingStationResponse;
import com.example.ev_station.model.response.ConnectorResponse;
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
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin screen for selecting a station & charger and managing connectors
 * with duplicate connector-number and capacity validation.
 */
public class AdminConnectorsActivity extends AppCompatActivity {

    public static final String EXTRA_STATION_ID = "extra_station_id";
    public static final String EXTRA_CHARGER_ID = "extra_charger_id";

    private static final String[] CONNECTOR_STATUSES = {
            "AVAILABLE",
            "OCCUPIED",
            "MAINTENANCE",
            "INACTIVE",
            "OUT_OF_SERVICE"
    };

    private ImageView ivBack;
    private TextView tvCount;
    private MaterialAutoCompleteTextView actvStation;
    private MaterialAutoCompleteTextView actvCharger;
    private LinearLayout layoutLoading;
    private LinearLayout layoutMessage;
    private TextView tvMessage;
    private MaterialButton btnRetry;
    private RecyclerView rvConnectors;
    private ExtendedFloatingActionButton fabAddConnector;

    private OwnerConnectorAdapter connectorAdapter;
    private AdminRepository adminRepository;
    private SessionManager sessionManager;

    private final List<ChargingStationResponse> stations = new ArrayList<>();
    private final Map<String, Long> stationIdByLabel = new HashMap<>();
    private final List<ChargerResponse> chargers = new ArrayList<>();
    private final Map<Long, ChargerResponse> chargerMap = new HashMap<>();
    private final List<ConnectorResponse> currentConnectors = new ArrayList<>();

    private Long selectedStationId = null;
    private Long selectedChargerId = null;

    private Call<List<ChargingStationResponse>> stationsCall;
    private Call<List<ChargerResponse>> chargersCall;
    private Call<List<ConnectorResponse>> connectorsCall;
    private Call<ConnectorResponse> saveCall;
    private Call<Void> deleteCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean mutationInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isSessionValid = false;

    public static Intent createIntent(
            Context context,
            Long stationId,
            Long chargerId
    ) {
        Intent intent = new Intent(context, AdminConnectorsActivity.class);
        if (stationId != null && stationId > 0) {
            intent.putExtra(EXTRA_STATION_ID, stationId);
        }
        if (chargerId != null && chargerId > 0) {
            intent.putExtra(EXTRA_CHARGER_ID, chargerId);
        }
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_connectors);

        long initStation = getIntent().getLongExtra(EXTRA_STATION_ID, -1L);
        long initCharger = getIntent().getLongExtra(EXTRA_CHARGER_ID, -1L);
        if (initStation > 0) {
            selectedStationId = initStation;
        }
        if (initCharger > 0) {
            selectedChargerId = initCharger;
        }

        sessionManager = new SessionManager(getApplicationContext());
        adminRepository = new AdminRepository(this);

        ivBack = findViewById(R.id.ivAdminConnectorsBack);
        tvCount = findViewById(R.id.tvAdminConnectorsCount);
        actvStation = findViewById(R.id.actvAdminConnectorStation);
        actvCharger = findViewById(R.id.actvAdminConnectorCharger);
        layoutLoading = findViewById(R.id.layoutAdminConnectorsLoading);
        layoutMessage = findViewById(R.id.layoutAdminConnectorsMessage);
        tvMessage = findViewById(R.id.tvAdminConnectorsMessage);
        btnRetry = findViewById(R.id.btnAdminConnectorsRetry);
        rvConnectors = findViewById(R.id.rvAdminConnectors);
        fabAddConnector = findViewById(R.id.fabAddAdminConnector);

        setupRecyclerView();
        setupListeners();
        showLoading();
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
        rvConnectors.setLayoutManager(new LinearLayoutManager(this));
        rvConnectors.setAdapter(connectorAdapter);
    }

    private void setupListeners() {
        ivBack.setOnClickListener(v -> finish());
        btnRetry.setOnClickListener(v -> validateSessionAndLoad());
        fabAddConnector.setOnClickListener(v -> {
            if (canMutate()) {
                if (selectedChargerId == null) {
                    showToast(getString(R.string.admin_connectors_empty_charger));
                } else {
                    showConnectorDialog(null);
                }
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
                        fetchStations();
                    }

                    @Override
                    public void onSessionDenied() {
                        if (!isActivityAvailable()) {
                            return;
                        }
                        connectorAdapter.setData(null, null);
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

    private void fetchStations() {
        if (!isActivityAvailable()) {
            return;
        }
        cancelListRequests();
        requestInProgress = true;
        updateButtons();
        showLoading();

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

                if (!response.isSuccessful() || response.body() == null) {
                    requestInProgress = false;
                    updateButtons();
                    if (response.isSuccessful()) {
                        showMessage(
                                getString(R.string.admin_stations_load_error),
                                true
                        );
                    } else {
                        handleLoadHttpError(response);
                    }
                    return;
                }

                setupStationDropdown(response.body());
                if (selectedStationId != null) {
                    fetchChargersForStation();
                } else {
                    requestInProgress = false;
                    updateButtons();
                    showMessage(
                            getString(R.string.admin_chargers_empty_station),
                            false
                    );
                }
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
                requestInProgress = false;
                updateButtons();
                showMessage(
                        AdminHelper.getNetworkErrorMessage(
                                AdminConnectorsActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void setupStationDropdown(List<ChargingStationResponse> items) {
        stations.clear();
        stationIdByLabel.clear();
        List<String> labels = new ArrayList<>();
        String selectedLabel = null;

        for (ChargingStationResponse station : items) {
            if (station == null || station.getId() == null) {
                continue;
            }
            stations.add(station);
            String city = AdminHelper.safeTrim(station.getCityVillage());
            String label = AdminHelper.safeTrim(station.getCpoName())
                    + (city.isEmpty() ? "" : " — " + city)
                    + " (#" + station.getId() + ")";
            labels.add(label);
            stationIdByLabel.put(label, station.getId());
            if (selectedStationId != null
                    && selectedStationId.equals(station.getId())) {
                selectedLabel = label;
            }
        }

        if (selectedStationId != null && selectedLabel == null) {
            selectedStationId = null;
        }
        if (selectedStationId == null && !stations.isEmpty()) {
            selectedStationId = stations.get(0).getId();
            selectedLabel = labels.get(0);
        }

        actvStation.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                labels
        ));
        if (selectedLabel != null) {
            actvStation.setText(selectedLabel, false);
        }

        actvStation.setOnItemClickListener((parent, view, position, id) -> {
            Object item = parent.getItemAtPosition(position);
            Long chosenId = stationIdByLabel.get(
                    item == null ? "" : item.toString()
            );
            if (chosenId != null && !chosenId.equals(selectedStationId)) {
                selectedStationId = chosenId;
                selectedChargerId = null;
                fetchChargersForStation();
            }
        });
    }

    private void fetchChargersForStation() {
        if (!isActivityAvailable() || selectedStationId == null) {
            requestInProgress = false;
            return;
        }
        if (chargersCall != null) {
            chargersCall.cancel();
        }
        requestInProgress = true;
        updateButtons();
        showLoading();

        chargersCall = adminRepository.getChargersByStationId(selectedStationId);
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
                    updateButtons();
                    if (response.isSuccessful()) {
                        showMessage(
                                getString(R.string.owner_chargers_load_error),
                                true
                        );
                    } else {
                        handleLoadHttpError(response);
                    }
                    return;
                }

                setupChargerDropdown(response.body());
                if (selectedChargerId != null) {
                    fetchConnectorsForCharger();
                } else {
                    requestInProgress = false;
                    currentConnectors.clear();
                    connectorAdapter.setData(null, chargerMap);
                    updateButtons();
                    showMessage(
                            getString(R.string.owner_connectors_no_chargers),
                            false
                    );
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
                updateButtons();
                showMessage(
                        AdminHelper.getNetworkErrorMessage(
                                AdminConnectorsActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void setupChargerDropdown(List<ChargerResponse> items) {
        chargers.clear();
        chargerMap.clear();
        List<String> labels = new ArrayList<>();
        int selectedIndex = 0;
        boolean foundSelected = false;

        for (ChargerResponse charger : items) {
            if (charger == null || charger.getId() == null) {
                continue;
            }
            chargers.add(charger);
            chargerMap.put(charger.getId(), charger);
            labels.add(formatChargerLabel(charger));
            if (selectedChargerId != null
                    && selectedChargerId.equals(charger.getId())) {
                selectedIndex = chargers.size() - 1;
                foundSelected = true;
            }
        }

        if (!foundSelected) {
            selectedChargerId = chargers.isEmpty() ? null : chargers.get(0).getId();
            selectedIndex = 0;
        }

        actvCharger.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                labels
        ));
        if (!labels.isEmpty()) {
            actvCharger.setText(labels.get(selectedIndex), false);
        } else {
            actvCharger.setText("", false);
        }

        actvCharger.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < chargers.size()) {
                Long chosen = chargers.get(position).getId();
                if (chosen != null && !chosen.equals(selectedChargerId)) {
                    selectedChargerId = chosen;
                    fetchConnectorsForCharger();
                }
            }
        });
    }

    private void fetchConnectorsForCharger() {
        if (!isActivityAvailable() || selectedChargerId == null) {
            requestInProgress = false;
            return;
        }
        if (connectorsCall != null) {
            connectorsCall.cancel();
        }
        requestInProgress = true;
        updateButtons();
        showLoading();

        connectorsCall =
                adminRepository.getConnectorsByChargerId(selectedChargerId);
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
                updateButtons();

                if (response.isSuccessful() && response.body() != null) {
                    currentConnectors.clear();
                    currentConnectors.addAll(response.body());
                    connectorAdapter.setData(currentConnectors, chargerMap);
                    if (currentConnectors.isEmpty()) {
                        showMessage(
                                getString(R.string.owner_connectors_empty),
                                false
                        );
                    } else {
                        showList(currentConnectors.size());
                    }
                } else if (response.isSuccessful()) {
                    showMessage(
                            getString(R.string.owner_connectors_load_error),
                            true
                    );
                } else {
                    handleLoadHttpError(response);
                }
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
                updateButtons();
                showMessage(
                        AdminHelper.getNetworkErrorMessage(
                                AdminConnectorsActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void showConnectorDialog(ConnectorResponse existing) {
        if (chargers.isEmpty() || selectedChargerId == null) {
            return;
        }
        boolean isEdit = existing != null;

        View view = LayoutInflater.from(this).inflate(
                R.layout.dialog_owner_connector, null, false
        );

        TextInputLayout tilCharger =
                view.findViewById(R.id.tilConnectorCharger);
        TextInputLayout tilNumber =
                view.findViewById(R.id.tilConnectorNumber);
        TextInputLayout tilStatus =
                view.findViewById(R.id.tilConnectorStatus);

        MaterialAutoCompleteTextView actvDialogCharger =
                view.findViewById(R.id.actvConnectorCharger);
        TextInputEditText etNumber = view.findViewById(R.id.etConnectorNumber);
        MaterialAutoCompleteTextView actvStatus =
                view.findViewById(R.id.actvConnectorStatus);

        List<String> chargerLabels = new ArrayList<>();
        int initIndex = 0;
        Long preselectedId = isEdit ? existing.getChargerId() : selectedChargerId;
        for (int i = 0; i < chargers.size(); i++) {
            ChargerResponse c = chargers.get(i);
            chargerLabels.add(formatChargerLabel(c));
            if (preselectedId != null && preselectedId.equals(c.getId())) {
                initIndex = i;
            }
        }
        final int[] chosenChargerIndex = {initIndex};

        actvDialogCharger.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                chargerLabels
        ));
        actvDialogCharger.setText(chargerLabels.get(initIndex), false);
        actvDialogCharger.setOnItemClickListener(
                (p, v, pos, id) -> chosenChargerIndex[0] = pos
        );

        actvStatus.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                CONNECTOR_STATUSES
        ));

        if (isEdit) {
            if (existing.getConnectorNumber() != null) {
                etNumber.setText(String.valueOf(existing.getConnectorNumber()));
            }
            String st = AdminHelper.safeTrim(existing.getStatus())
                    .toUpperCase(Locale.ROOT);
            actvStatus.setText(
                    st.isEmpty() ? CONNECTOR_STATUSES[0] : st,
                    false
            );
        } else {
            actvStatus.setText(CONNECTOR_STATUSES[0], false);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(
                        isEdit
                                ? R.string.owner_connector_edit_title
                                : R.string.owner_connector_add_title
                )
                .setView(view)
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(R.string.admin_save, null)
                .create();

        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(btn -> {
                    tilCharger.setError(null);
                    tilNumber.setError(null);
                    tilStatus.setError(null);

                    boolean valid = true;
                    Long targetChargerId = null;
                    if (chosenChargerIndex[0] >= 0
                            && chosenChargerIndex[0] < chargers.size()) {
                        targetChargerId = chargers
                                .get(chosenChargerIndex[0])
                                .getId();
                    }
                    if (targetChargerId == null || targetChargerId <= 0) {
                        tilCharger.setError(
                                getString(R.string.owner_connector_charger_required)
                        );
                        valid = false;
                    }

                    String numText = etNumber.getText() != null
                            ? etNumber.getText().toString().trim() : "";
                    int number = 0;
                    try {
                        number = Integer.parseInt(numText);
                        if (number <= 0) {
                            tilNumber.setError(getString(
                                    R.string.owner_connector_number_invalid
                            ));
                            valid = false;
                        }
                    } catch (NumberFormatException ex) {
                        tilNumber.setError(getString(
                                R.string.owner_connector_number_invalid
                        ));
                        valid = false;
                    }

                    String status = actvStatus.getText() != null
                            ? actvStatus.getText().toString().trim() : "";
                    if (status.isEmpty()) {
                        tilStatus.setError(getString(
                                R.string.owner_connector_status_required
                        ));
                        valid = false;
                    }

                    Long excludeId = isEdit ? existing.getId() : null;
                    if (valid && selectedChargerId != null
                            && selectedChargerId.equals(targetChargerId)
                            && isDuplicateNumber(number, excludeId)) {
                        tilNumber.setError(getString(
                                R.string.owner_connector_number_duplicate
                        ));
                        valid = false;
                    }

                    if (!valid) {
                        return;
                    }

                    ConnectorRequest request = new ConnectorRequest(
                            number, status, targetChargerId
                    );
                    dialog.dismiss();
                    if (isEdit) {
                        submitUpdateConnector(existing.getId(), request);
                    } else {
                        submitCreateConnector(request);
                    }
                }));

        dialog.show();
    }

    private boolean isDuplicateNumber(int number, Long excludeId) {
        for (ConnectorResponse c : currentConnectors) {
            if (c.getId() != null && c.getId().equals(excludeId)) {
                continue;
            }
            if (c.getConnectorNumber() != null && c.getConnectorNumber() == number) {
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
        updateButtons();
        saveCall = adminRepository.createConnector(request);
        saveCall.enqueue(createMutationCallback(
                getString(R.string.owner_connector_created)
        ));
    }

    private void submitUpdateConnector(
            Long connectorId,
            ConnectorRequest request
    ) {
        if (!canMutate() || connectorId == null || connectorId <= 0) {
            return;
        }
        mutationInProgress = true;
        updateButtons();
        saveCall = adminRepository.updateConnector(connectorId, request);
        saveCall.enqueue(createMutationCallback(
                getString(R.string.owner_connector_updated)
        ));
    }

    private Callback<ConnectorResponse> createMutationCallback(
            String successMessage
    ) {
        return new Callback<ConnectorResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ConnectorResponse> call,
                    @NonNull Response<ConnectorResponse> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveCall) {
                    return;
                }
                saveCall = null;
                mutationInProgress = false;
                updateButtons();

                if (response.isSuccessful()) {
                    showToast(successMessage);
                    fetchConnectorsForCharger();
                } else {
                    handleMutationHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ConnectorResponse> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != saveCall) {
                    return;
                }
                saveCall = null;
                mutationInProgress = false;
                updateButtons();
                showToast(AdminHelper.getNetworkErrorMessage(
                        AdminConnectorsActivity.this, throwable
                ));
            }
        };
    }

    private void confirmDeleteConnector(ConnectorResponse connector) {
        int num = connector.getConnectorNumber() != null
                ? connector.getConnectorNumber() : 0;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.owner_connector_delete_title)
                .setMessage(getString(
                        R.string.owner_connector_delete_message, num
                ))
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(
                        R.string.admin_delete,
                        (d, w) -> submitDeleteConnector(connector.getId())
                )
                .show();
    }

    private void submitDeleteConnector(Long connectorId) {
        if (!canMutate() || connectorId == null || connectorId <= 0) {
            return;
        }
        mutationInProgress = true;
        updateButtons();
        deleteCall = adminRepository.deleteConnector(connectorId);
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
                    showToast(getString(R.string.owner_connector_deleted));
                    fetchConnectorsForCharger();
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
                        AdminConnectorsActivity.this, throwable
                ));
            }
        });
    }

    private String formatChargerLabel(ChargerResponse charger) {
        String type = AdminHelper.safeTrim(charger.getChargerType());
        if (type.isEmpty()) {
            type = getString(R.string.station_details_unknown);
        }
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
        rvConnectors.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
    }

    private void showList(int count) {
        layoutLoading.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.GONE);
        rvConnectors.setVisibility(View.VISIBLE);
        tvCount.setVisibility(View.VISIBLE);
        tvCount.setText(getString(R.string.owner_connectors_count, count));
    }

    private void showMessage(String message, boolean showRetry) {
        layoutLoading.setVisibility(View.GONE);
        rvConnectors.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.VISIBLE);
        tvMessage.setText(message);
        btnRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
    }

    private void updateButtons() {
        boolean enabled = isSessionValid
                && !requestInProgress
                && !mutationInProgress
                && selectedChargerId != null;
        fabAddConnector.setEnabled(enabled);
        if (connectorAdapter != null) {
            connectorAdapter.setActionsEnabled(enabled);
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

    private void cancelListRequests() {
        if (stationsCall != null) {
            stationsCall.cancel();
            stationsCall = null;
        }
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
        cancelListRequests();
        if (saveCall != null) {
            saveCall.cancel();
            saveCall = null;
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
