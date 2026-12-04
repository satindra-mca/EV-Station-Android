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
import com.example.ev_station.adapter.AdminChargerAdapter;
import com.example.ev_station.model.request.ChargerRequest;
import com.example.ev_station.model.response.ApiErrorResponse;
import com.example.ev_station.model.response.ChargerPricingResponse;
import com.example.ev_station.model.response.ChargerResponse;
import com.example.ev_station.model.response.ChargingStationResponse;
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

import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin screen for selecting a charging station and managing its chargers
 * using dynamic server-configured pricing options from GET /api/admin/charger-pricing.
 */
public class AdminChargersActivity extends AppCompatActivity {

    public static final String EXTRA_STATION_ID = "extra_station_id";

    private ImageView ivBack;
    private TextView tvCount;
    private MaterialAutoCompleteTextView actvStation;
    private LinearLayout layoutLoading;
    private LinearLayout layoutMessage;
    private TextView tvMessage;
    private MaterialButton btnRetry;
    private RecyclerView rvChargers;
    private ExtendedFloatingActionButton fabAddCharger;

    private AdminChargerAdapter chargerAdapter;
    private AdminRepository adminRepository;
    private SessionManager sessionManager;

    private final List<ChargingStationResponse> stations = new ArrayList<>();
    private final Map<String, Long> stationIdByLabel = new HashMap<>();
    private final List<ChargerPricingResponse> pricingOptions = new ArrayList<>();
    private final Map<String, String> typeByOptionLabel = new HashMap<>();
    private Long selectedStationId = null;

    private Call<List<ChargingStationResponse>> stationsCall;
    private Call<List<ChargerPricingResponse>> pricingCall;
    private Call<List<ChargerResponse>> chargersCall;
    private Call<ChargerResponse> saveCall;
    private Call<Void> deleteCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean mutationInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isSessionValid = false;

    public static Intent createIntent(Context context, Long stationId) {
        Intent intent = new Intent(context, AdminChargersActivity.class);
        if (stationId != null && stationId > 0) {
            intent.putExtra(EXTRA_STATION_ID, stationId);
        }
        return intent;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_chargers);

        long initialStation = getIntent().getLongExtra(EXTRA_STATION_ID, -1L);
        if (initialStation > 0) {
            selectedStationId = initialStation;
        }

        sessionManager = new SessionManager(getApplicationContext());
        adminRepository = new AdminRepository(this);

        ivBack = findViewById(R.id.ivAdminChargersBack);
        tvCount = findViewById(R.id.tvAdminChargersCount);
        actvStation = findViewById(R.id.actvAdminChargerStation);
        layoutLoading = findViewById(R.id.layoutAdminChargersLoading);
        layoutMessage = findViewById(R.id.layoutAdminChargersMessage);
        tvMessage = findViewById(R.id.tvAdminChargersMessage);
        btnRetry = findViewById(R.id.btnAdminChargersRetry);
        rvChargers = findViewById(R.id.rvAdminChargers);
        fabAddCharger = findViewById(R.id.fabAddAdminCharger);

        setupRecyclerView();
        setupListeners();
        showLoading();
    }

    private void setupRecyclerView() {
        chargerAdapter = new AdminChargerAdapter();
        chargerAdapter.setOnChargerActionListener(
                new AdminChargerAdapter.OnChargerActionListener() {
                    @Override
                    public void onEditCharger(ChargerResponse charger) {
                        if (canMutate()) {
                            showChargerDialog(charger);
                        }
                    }

                    @Override
                    public void onManageConnectors(ChargerResponse charger) {
                        if (isSessionValid
                                && selectedStationId != null
                                && charger.getId() != null) {
                            startActivity(AdminConnectorsActivity.createIntent(
                                    AdminChargersActivity.this,
                                    selectedStationId,
                                    charger.getId()
                            ));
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
        rvChargers.setLayoutManager(new LinearLayoutManager(this));
        rvChargers.setAdapter(chargerAdapter);
    }

    private void setupListeners() {
        ivBack.setOnClickListener(v -> finish());
        btnRetry.setOnClickListener(v -> validateSessionAndLoad());
        fabAddCharger.setOnClickListener(v -> {
            if (canMutate()) {
                if (selectedStationId == null) {
                    showToast(getString(R.string.admin_chargers_empty_station));
                } else if (pricingOptions.isEmpty()) {
                    showToast(getString(R.string.owner_charger_pricing_empty));
                } else {
                    showChargerDialog(null);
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
                        loadInitialMetadata();
                    }

                    @Override
                    public void onSessionDenied() {
                        if (!isActivityAvailable()) {
                            return;
                        }
                        chargerAdapter.setChargers(null);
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

    private void loadInitialMetadata() {
        if (!isActivityAvailable()) {
            return;
        }
        cancelListRequests();
        requestInProgress = true;
        updateButtons();
        showLoading();

        pricingCall = adminRepository.getAdminChargerPricing();
        pricingCall.enqueue(new Callback<List<ChargerPricingResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<ChargerPricingResponse>> call,
                    @NonNull Response<List<ChargerPricingResponse>> response
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != pricingCall) {
                    return;
                }
                pricingCall = null;

                if (!response.isSuccessful() || response.body() == null) {
                    requestInProgress = false;
                    updateButtons();
                    if (response.isSuccessful()) {
                        showMessage(
                                getString(R.string.owner_charger_pricing_load_error),
                                true
                        );
                    } else {
                        handleLoadHttpError(response);
                    }
                    return;
                }

                storePricing(response.body());
                fetchStations();
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<ChargerPricingResponse>> call,
                    @NonNull Throwable throwable
            ) {
                if (!isActivityAvailable()
                        || call.isCanceled()
                        || call != pricingCall) {
                    return;
                }
                pricingCall = null;
                requestInProgress = false;
                updateButtons();
                showMessage(
                        AdminHelper.getNetworkErrorMessage(
                                AdminChargersActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void fetchStations() {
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
                    fetchChargersForSelectedStation();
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
                                AdminChargersActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void storePricing(List<ChargerPricingResponse> items) {
        pricingOptions.clear();
        typeByOptionLabel.clear();
        for (ChargerPricingResponse item : items) {
            if (item != null && item.getChargerType() != null) {
                pricingOptions.add(item);
                String priceText = item.getPricePerKwh() != null
                        ? item.getPricePerKwh()
                                .setScale(2, RoundingMode.HALF_UP)
                                .toPlainString()
                        : "0.00";
                String label = getString(
                        R.string.owner_charger_type_option,
                        item.getChargerType().trim(),
                        priceText
                );
                typeByOptionLabel.put(label, item.getChargerType().trim());
            }
        }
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

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                labels
        );
        actvStation.setAdapter(adapter);
        if (selectedLabel != null) {
            actvStation.setText(selectedLabel, false);
        }

        actvStation.setOnItemClickListener((parent, view, position, id) -> {
            Object item = parent.getItemAtPosition(position);
            String chosenLabel = item == null ? "" : item.toString();
            Long chosenId = stationIdByLabel.get(chosenLabel);
            if (chosenId != null && !chosenId.equals(selectedStationId)) {
                selectedStationId = chosenId;
                fetchChargersForSelectedStation();
            }
        });
    }

    private void fetchChargersForSelectedStation() {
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
                requestInProgress = false;
                updateButtons();

                if (response.isSuccessful() && response.body() != null) {
                    List<ChargerResponse> list = response.body();
                    chargerAdapter.setChargers(list);
                    if (list.isEmpty()) {
                        showMessage(
                                getString(R.string.owner_chargers_empty),
                                false
                        );
                    } else {
                        showList(list.size());
                    }
                } else if (response.isSuccessful()) {
                    showMessage(
                            getString(R.string.owner_chargers_load_error),
                            true
                    );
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
                updateButtons();
                showMessage(
                        AdminHelper.getNetworkErrorMessage(
                                AdminChargersActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void showChargerDialog(ChargerResponse existing) {
        if (selectedStationId == null) {
            return;
        }
        boolean isEdit = existing != null;

        View view = LayoutInflater.from(this).inflate(
                R.layout.dialog_owner_charger, null, false
        );

        TextInputLayout tilType = view.findViewById(R.id.tilChargerType);
        TextInputLayout tilRating = view.findViewById(R.id.tilChargerRating);
        TextInputLayout tilConnRating = view.findViewById(R.id.tilConnectorRating);
        TextInputLayout tilCount = view.findViewById(R.id.tilConnectorCount);

        MaterialAutoCompleteTextView actvType =
                view.findViewById(R.id.actvChargerType);
        TextInputEditText etRating = view.findViewById(R.id.etChargerRating);
        TextInputEditText etConnRating =
                view.findViewById(R.id.etConnectorRating);
        TextInputEditText etCount = view.findViewById(R.id.etConnectorCount);

        List<String> optionLabels = new ArrayList<>();
        String preselectedOption = null;
        for (ChargerPricingResponse item : pricingOptions) {
            String priceText = item.getPricePerKwh() != null
                    ? item.getPricePerKwh()
                            .setScale(2, RoundingMode.HALF_UP)
                            .toPlainString()
                    : "0.00";
            String label = getString(
                    R.string.owner_charger_type_option,
                    item.getChargerType().trim(),
                    priceText
            );
            optionLabels.add(label);
            if (isEdit && item.getChargerType().trim()
                    .equals(AdminHelper.safeTrim(existing.getChargerType()))) {
                preselectedOption = label;
            }
        }

        actvType.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                optionLabels
        ));

        if (isEdit) {
            if (preselectedOption != null) {
                actvType.setText(preselectedOption, false);
            } else {
                actvType.setText(
                        AdminHelper.safeTrim(existing.getChargerType()),
                        false
                );
            }
            etRating.setText(AdminHelper.safeTrim(existing.getChargerRating()));
            etConnRating.setText(
                    AdminHelper.safeTrim(existing.getConnectorRating())
            );
            if (existing.getNoOfConnector() != null) {
                etCount.setText(String.valueOf(existing.getNoOfConnector()));
            }
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(
                        isEdit
                                ? R.string.owner_charger_edit_title
                                : R.string.owner_charger_add_title
                )
                .setView(view)
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(R.string.admin_save, null)
                .create();

        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(btn -> {
                    tilType.setError(null);
                    tilRating.setError(null);
                    tilConnRating.setError(null);
                    tilCount.setError(null);

                    String rawType = actvType.getText() != null
                            ? actvType.getText().toString().trim() : "";
                    String chargerType = typeByOptionLabel.containsKey(rawType)
                            ? typeByOptionLabel.get(rawType)
                            : rawType;
                    String rating = etRating.getText() != null
                            ? etRating.getText().toString().trim() : "";
                    String connRating = etConnRating.getText() != null
                            ? etConnRating.getText().toString().trim() : "";
                    String countText = etCount.getText() != null
                            ? etCount.getText().toString().trim() : "";

                    boolean valid = true;
                    if (chargerType == null || chargerType.isEmpty()) {
                        tilType.setError(
                                getString(R.string.admin_charger_type_invalid)
                        );
                        valid = false;
                    }
                    if (rating.isEmpty()) {
                        tilRating.setError(
                                getString(R.string.owner_charger_rating_required)
                        );
                        valid = false;
                    }
                    if (connRating.isEmpty()) {
                        tilConnRating.setError(getString(
                                R.string.owner_charger_connector_rating_required
                        ));
                        valid = false;
                    }

                    int count = 0;
                    try {
                        count = Integer.parseInt(countText);
                        if (count <= 0) {
                            tilCount.setError(getString(
                                    R.string.owner_charger_count_invalid
                            ));
                            valid = false;
                        }
                    } catch (NumberFormatException ex) {
                        tilCount.setError(getString(
                                R.string.owner_charger_count_invalid
                        ));
                        valid = false;
                    }

                    if (!valid) {
                        return;
                    }

                    ChargerRequest request = new ChargerRequest(
                            chargerType,
                            rating,
                            connRating,
                            count,
                            selectedStationId
                    );
                    dialog.dismiss();
                    if (isEdit) {
                        submitUpdateCharger(existing.getId(), request);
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
        updateButtons();
        saveCall = adminRepository.createCharger(request);
        saveCall.enqueue(createMutationCallback(
                getString(R.string.owner_charger_created)
        ));
    }

    private void submitUpdateCharger(Long chargerId, ChargerRequest request) {
        if (!canMutate() || chargerId == null || chargerId <= 0) {
            return;
        }
        mutationInProgress = true;
        updateButtons();
        saveCall = adminRepository.updateCharger(chargerId, request);
        saveCall.enqueue(createMutationCallback(
                getString(R.string.owner_charger_updated)
        ));
    }

    private Callback<ChargerResponse> createMutationCallback(
            String successMessage
    ) {
        return new Callback<ChargerResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ChargerResponse> call,
                    @NonNull Response<ChargerResponse> response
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
                    fetchChargersForSelectedStation();
                } else {
                    handleMutationHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ChargerResponse> call,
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
                        AdminChargersActivity.this, throwable
                ));
            }
        };
    }

    private void confirmDeleteCharger(ChargerResponse charger) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.owner_charger_delete_title)
                .setMessage(getString(
                        R.string.owner_charger_delete_message,
                        AdminHelper.safeTrim(charger.getChargerType())
                ))
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(
                        R.string.admin_delete,
                        (d, w) -> submitDeleteCharger(charger.getId())
                )
                .show();
    }

    private void submitDeleteCharger(Long chargerId) {
        if (!canMutate() || chargerId == null || chargerId <= 0) {
            return;
        }
        mutationInProgress = true;
        updateButtons();
        deleteCall = adminRepository.deleteCharger(chargerId);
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
                    showToast(getString(R.string.owner_charger_deleted));
                    fetchChargersForSelectedStation();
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
                        AdminChargersActivity.this, throwable
                ));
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
        rvChargers.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
    }

    private void showList(int count) {
        layoutLoading.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.GONE);
        rvChargers.setVisibility(View.VISIBLE);
        tvCount.setVisibility(View.VISIBLE);
        tvCount.setText(getString(R.string.owner_chargers_count, count));
    }

    private void showMessage(String message, boolean showRetry) {
        layoutLoading.setVisibility(View.GONE);
        rvChargers.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.VISIBLE);
        tvMessage.setText(message);
        btnRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
    }

    private void updateButtons() {
        boolean enabled = isSessionValid
                && !requestInProgress
                && !mutationInProgress
                && selectedStationId != null;
        fabAddCharger.setEnabled(enabled);
        if (chargerAdapter != null) {
            chargerAdapter.setActionsEnabled(enabled);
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
        if (pricingCall != null) {
            pricingCall.cancel();
            pricingCall = null;
        }
        if (stationsCall != null) {
            stationsCall.cancel();
            stationsCall = null;
        }
        if (chargersCall != null) {
            chargersCall.cancel();
            chargersCall = null;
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
