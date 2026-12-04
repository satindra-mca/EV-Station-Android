package com.example.ev_station.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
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
import com.example.ev_station.adapter.AdminStationAdapter;
import com.example.ev_station.model.request.ChargingStationRequest;
import com.example.ev_station.model.response.ApiErrorResponse;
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

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Admin screen for searching, creating, editing and deleting charging stations.
 */
public class AdminStationsActivity extends AppCompatActivity {

    private static final String[] OWNERSHIP_TYPES = {"Private", "Government"};
    private static final String[] STATION_STATUSES = {"ACTIVE", "INACTIVE"};

    private ImageView ivBack;
    private TextView tvCount;
    private TextInputEditText etSearch;
    private LinearLayout layoutLoading;
    private LinearLayout layoutMessage;
    private TextView tvMessage;
    private MaterialButton btnRetry;
    private RecyclerView rvStations;
    private ExtendedFloatingActionButton fabAddStation;

    private AdminStationAdapter stationAdapter;
    private AdminRepository adminRepository;
    private SessionManager sessionManager;

    private final List<ChargingStationResponse> allStations = new ArrayList<>();
    private String searchQuery = "";

    private Call<List<ChargingStationResponse>> stationsCall;
    private Call<ChargingStationResponse> saveCall;
    private Call<Void> deleteCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean mutationInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean isSessionValid = false;

    public static Intent createIntent(Context context) {
        return new Intent(context, AdminStationsActivity.class);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_stations);

        sessionManager = new SessionManager(getApplicationContext());
        adminRepository = new AdminRepository(this);

        ivBack = findViewById(R.id.ivAdminStationsBack);
        tvCount = findViewById(R.id.tvAdminStationsCount);
        etSearch = findViewById(R.id.etAdminStationSearch);
        layoutLoading = findViewById(R.id.layoutAdminStationsLoading);
        layoutMessage = findViewById(R.id.layoutAdminStationsMessage);
        tvMessage = findViewById(R.id.tvAdminStationsMessage);
        btnRetry = findViewById(R.id.btnAdminStationsRetry);
        rvStations = findViewById(R.id.rvAdminStations);
        fabAddStation = findViewById(R.id.fabAddAdminStation);

        setupRecyclerView();
        setupListeners();
        showLoading();
    }

    private void setupRecyclerView() {
        stationAdapter = new AdminStationAdapter();
        stationAdapter.setOnStationActionListener(
                new AdminStationAdapter.OnStationActionListener() {
                    @Override
                    public void onEditStation(ChargingStationResponse station) {
                        if (canMutate()) {
                            showStationDialog(station);
                        }
                    }

                    @Override
                    public void onManageChargers(ChargingStationResponse station) {
                        if (isSessionValid && station.getId() != null) {
                            startActivity(AdminChargersActivity.createIntent(
                                    AdminStationsActivity.this,
                                    station.getId()
                            ));
                        }
                    }

                    @Override
                    public void onDeleteStation(ChargingStationResponse station) {
                        if (canMutate()) {
                            confirmDeleteStation(station);
                        }
                    }
                }
        );
        rvStations.setLayoutManager(new LinearLayoutManager(this));
        rvStations.setAdapter(stationAdapter);
    }

    private void setupListeners() {
        ivBack.setOnClickListener(v -> finish());
        btnRetry.setOnClickListener(v -> validateSessionAndLoad());
        fabAddStation.setOnClickListener(v -> {
            if (canMutate()) {
                showStationDialog(null);
            }
        });
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString().trim();
                if (!allStations.isEmpty()) {
                    applyFilter();
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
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
                        stationAdapter.setStations(null);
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
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }
        cancelListRequest();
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
                requestInProgress = false;
                updateButtons();

                if (response.isSuccessful() && response.body() != null) {
                    allStations.clear();
                    allStations.addAll(response.body());
                    applyFilter();
                } else if (response.isSuccessful()) {
                    showMessage(
                            getString(R.string.admin_stations_load_error),
                            true
                    );
                } else {
                    handleLoadHttpError(response);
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
                                AdminStationsActivity.this, throwable
                        ),
                        true
                );
            }
        });
    }

    private void applyFilter() {
        String q = searchQuery.toLowerCase(Locale.ROOT);
        List<ChargingStationResponse> filtered = new ArrayList<>();
        for (ChargingStationResponse station : allStations) {
            if (station == null) {
                continue;
            }
            if (q.isEmpty() || matchesQuery(station, q)) {
                filtered.add(station);
            }
        }
        stationAdapter.setStations(filtered);
        if (filtered.isEmpty()) {
            showMessage(getString(R.string.admin_stations_empty), false);
        } else {
            showList(filtered.size());
        }
    }

    private boolean matchesQuery(ChargingStationResponse s, String q) {
        return containsIgnoreCase(s.getCpoName(), q)
                || containsIgnoreCase(s.getCityVillage(), q)
                || containsIgnoreCase(s.getDistrict(), q)
                || containsIgnoreCase(s.getState(), q)
                || containsIgnoreCase(s.getLocation(), q);
    }

    private boolean containsIgnoreCase(String field, String q) {
        return field != null && field.toLowerCase(Locale.ROOT).contains(q);
    }

    private void showStationDialog(ChargingStationResponse existing) {
        boolean isEdit = existing != null;

        View view = LayoutInflater.from(this).inflate(
                R.layout.dialog_admin_station, null, false
        );

        TextInputLayout tilName = view.findViewById(R.id.tilStationName);
        TextInputLayout tilOwnership = view.findViewById(R.id.tilStationOwnership);
        TextInputLayout tilState = view.findViewById(R.id.tilStationState);
        TextInputLayout tilDistrict = view.findViewById(R.id.tilStationDistrict);
        TextInputLayout tilCity = view.findViewById(R.id.tilStationCity);
        TextInputLayout tilLocation = view.findViewById(R.id.tilStationLocation);
        TextInputLayout tilLat = view.findViewById(R.id.tilStationLatitude);
        TextInputLayout tilLng = view.findViewById(R.id.tilStationLongitude);
        TextInputLayout tilStatus = view.findViewById(R.id.tilStationStatus);

        TextInputEditText etName = view.findViewById(R.id.etStationName);
        MaterialAutoCompleteTextView actvOwnership =
                view.findViewById(R.id.actvStationOwnership);
        TextInputEditText etState = view.findViewById(R.id.etStationState);
        TextInputEditText etDistrict = view.findViewById(R.id.etStationDistrict);
        TextInputEditText etCity = view.findViewById(R.id.etStationCity);
        TextInputEditText etLocation = view.findViewById(R.id.etStationLocation);
        TextInputEditText etLat = view.findViewById(R.id.etStationLatitude);
        TextInputEditText etLng = view.findViewById(R.id.etStationLongitude);
        MaterialAutoCompleteTextView actvStatus =
                view.findViewById(R.id.actvStationStatus);

        actvOwnership.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                OWNERSHIP_TYPES
        ));
        actvStatus.setAdapter(new ArrayAdapter<>(
                this,
                android.R.layout.simple_dropdown_item_1line,
                STATION_STATUSES
        ));

        if (isEdit) {
            etName.setText(AdminHelper.safeTrim(existing.getCpoName()));
            actvOwnership.setText(
                    AdminHelper.safeTrim(existing.getGovtPrivate()),
                    false
            );
            etState.setText(AdminHelper.safeTrim(existing.getState()));
            etDistrict.setText(AdminHelper.safeTrim(existing.getDistrict()));
            etCity.setText(AdminHelper.safeTrim(existing.getCityVillage()));
            etLocation.setText(AdminHelper.safeTrim(existing.getLocation()));
            if (existing.getLatitude() != null) {
                etLat.setText(String.valueOf(existing.getLatitude()));
            }
            if (existing.getLongitude() != null) {
                etLng.setText(String.valueOf(existing.getLongitude()));
            }
            String st = AdminHelper.safeTrim(existing.getStatus())
                    .toUpperCase(Locale.ROOT);
            actvStatus.setText(st.isEmpty() ? STATION_STATUSES[0] : st, false);
        } else {
            actvOwnership.setText(OWNERSHIP_TYPES[0], false);
            actvStatus.setText(STATION_STATUSES[0], false);
            tilStatus.setVisibility(View.GONE);
        }

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(
                        isEdit
                                ? R.string.admin_station_edit_title
                                : R.string.admin_station_add_title
                )
                .setView(view)
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(R.string.admin_save, null)
                .create();

        dialog.setOnShowListener(d -> dialog
                .getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(btn -> {
                    tilName.setError(null);
                    tilOwnership.setError(null);
                    tilState.setError(null);
                    tilDistrict.setError(null);
                    tilCity.setError(null);
                    tilLocation.setError(null);
                    tilLat.setError(null);
                    tilLng.setError(null);

                    String name = readTrim(etName);
                    String ownership = actvOwnership.getText() != null
                            ? actvOwnership.getText().toString().trim() : "";
                    String state = readTrim(etState);
                    String district = readTrim(etDistrict);
                    String city = readTrim(etCity);
                    String location = readTrim(etLocation);
                    String latText = readTrim(etLat);
                    String lngText = readTrim(etLng);
                    String status = actvStatus.getText() != null
                            ? actvStatus.getText().toString().trim()
                            : STATION_STATUSES[0];

                    boolean valid = true;
                    String req = getString(R.string.admin_station_field_required);
                    if (name.isEmpty()) {
                        tilName.setError(req);
                        valid = false;
                    }
                    if (ownership.isEmpty()) {
                        tilOwnership.setError(req);
                        valid = false;
                    }
                    if (state.isEmpty()) {
                        tilState.setError(req);
                        valid = false;
                    }
                    if (district.isEmpty()) {
                        tilDistrict.setError(req);
                        valid = false;
                    }
                    if (city.isEmpty()) {
                        tilCity.setError(req);
                        valid = false;
                    }
                    if (location.isEmpty()) {
                        tilLocation.setError(req);
                        valid = false;
                    }

                    Double lat = null;
                    Double lng = null;
                    if (latText.isEmpty() != lngText.isEmpty()) {
                        String pairErr = getString(
                                R.string.admin_station_coords_pair_error
                        );
                        tilLat.setError(pairErr);
                        tilLng.setError(pairErr);
                        valid = false;
                    } else if (!latText.isEmpty()) {
                        try {
                            lat = Double.parseDouble(latText);
                            lng = Double.parseDouble(lngText);
                            if (lat < -90.0 || lat > 90.0) {
                                tilLat.setError(getString(
                                        R.string.admin_station_coords_invalid
                                ));
                                valid = false;
                            }
                            if (lng < -180.0 || lng > 180.0) {
                                tilLng.setError(getString(
                                        R.string.admin_station_coords_invalid
                                ));
                                valid = false;
                            }
                        } catch (NumberFormatException ex) {
                            tilLat.setError(getString(
                                    R.string.admin_station_coords_invalid
                            ));
                            valid = false;
                        }
                    }

                    if (!valid) {
                        return;
                    }

                    ChargingStationRequest request = new ChargingStationRequest(
                            name, ownership, state, district, city,
                            location, lat, lng, isEdit ? status : "ACTIVE"
                    );
                    dialog.dismiss();
                    if (isEdit) {
                        submitUpdateStation(existing.getId(), request);
                    } else {
                        submitCreateStation(request);
                    }
                }));

        dialog.show();
    }

    private String readTrim(TextInputEditText editText) {
        return editText.getText() != null
                ? editText.getText().toString().trim()
                : "";
    }

    private void submitCreateStation(ChargingStationRequest request) {
        if (!canMutate()) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        saveCall = adminRepository.createStation(request);
        saveCall.enqueue(createMutationCallback(
                getString(R.string.admin_station_created)
        ));
    }

    private void submitUpdateStation(
            Long stationId,
            ChargingStationRequest request
    ) {
        if (!canMutate() || stationId == null || stationId <= 0) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        saveCall = adminRepository.updateStation(stationId, request);
        saveCall.enqueue(createMutationCallback(
                getString(R.string.admin_station_updated)
        ));
    }

    private Callback<ChargingStationResponse> createMutationCallback(
            String successMessage
    ) {
        return new Callback<ChargingStationResponse>() {
            @Override
            public void onResponse(
                    @NonNull Call<ChargingStationResponse> call,
                    @NonNull Response<ChargingStationResponse> response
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
                    fetchStations();
                } else {
                    handleMutationHttpError(response);
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<ChargingStationResponse> call,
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
                        AdminStationsActivity.this, throwable
                ));
            }
        };
    }

    private void confirmDeleteStation(ChargingStationResponse station) {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.admin_station_delete_title)
                .setMessage(getString(
                        R.string.admin_station_delete_message,
                        AdminHelper.safeTrim(station.getCpoName())
                ))
                .setNegativeButton(R.string.admin_cancel, (d, w) -> d.dismiss())
                .setPositiveButton(
                        R.string.admin_delete,
                        (d, w) -> submitDeleteStation(station.getId())
                )
                .show();
    }

    private void submitDeleteStation(Long stationId) {
        if (!canMutate() || stationId == null || stationId <= 0) {
            return;
        }
        mutationInProgress = true;
        updateButtons();

        deleteCall = adminRepository.deleteStation(stationId);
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
                    showToast(getString(R.string.admin_station_deleted));
                    fetchStations();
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
                        AdminStationsActivity.this, throwable
                ));
            }
        });
    }

    private void handleLoadHttpError(Response<?> response) {
        stationAdapter.setStations(null);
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
        rvStations.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
    }

    private void showList(int count) {
        layoutLoading.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.GONE);
        rvStations.setVisibility(View.VISIBLE);
        tvCount.setVisibility(View.VISIBLE);
        tvCount.setText(getString(R.string.admin_stations_count, count));
    }

    private void showMessage(String message, boolean showRetry) {
        layoutLoading.setVisibility(View.GONE);
        rvStations.setVisibility(View.GONE);
        tvCount.setVisibility(View.GONE);
        layoutMessage.setVisibility(View.VISIBLE);
        tvMessage.setText(message);
        btnRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
    }

    private void updateButtons() {
        boolean enabled = isSessionValid
                && !requestInProgress
                && !mutationInProgress;
        fabAddStation.setEnabled(enabled);
        if (stationAdapter != null) {
            stationAdapter.setActionsEnabled(enabled);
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
        if (stationsCall != null) {
            stationsCall.cancel();
            stationsCall = null;
        }
        requestInProgress = false;
    }

    private void cancelAllRequests() {
        cancelListRequest();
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
