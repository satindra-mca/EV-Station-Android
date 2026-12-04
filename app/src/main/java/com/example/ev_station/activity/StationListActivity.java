package com.example.ev_station.activity;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ev_station.R;
import com.example.ev_station.adapter.StationAdapter;
import com.example.ev_station.model.response.ChargingStationResponse;
import com.example.ev_station.repository.StationRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

import com.example.ev_station.utils.BottomNavigationHelper;

/**
 * Displays charging stations retrieved from the backend.
 *
 * Handles authentication, asynchronous API requests,
 * loading states, errors and lifecycle cleanup.
 */
public class StationListActivity extends AppCompatActivity {

    public static final String EXTRA_SEARCH_QUERY = "search_query";

    public static Intent createSearchIntent(Context context, String query) {
        Intent intent = new Intent(context, StationListActivity.class);
        if (!TextUtils.isEmpty(query)) {
            intent.putExtra(EXTRA_SEARCH_QUERY, query);
        }
        return intent;
    }

    private ImageView ivStationBack;
    private ImageView ivStationMessage;
    private EditText etStationSearch;
    private ImageView ivStationSearchClear;

    private TextView tvStationCount;
    private TextView tvStationMessage;

    private RecyclerView rvStations;

    private LinearLayout layoutStationLoading;
    private LinearLayout layoutStationMessage;

    private MaterialButton btnStationRetry;

    private StationAdapter stationAdapter;
    private final List<ChargingStationResponse> allStations = new ArrayList<>();
    private String currentQuery = "";
    private StationRepository stationRepository;
    private SessionManager sessionManager;

    private BottomNavigationHelper bottomNavigationHelper;

    private Call<List<ChargingStationResponse>> stationCall;

    private final ExecutorService sessionExecutor =
            Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean stationsLoaded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        setContentView(R.layout.activity_station_list);

        sessionManager = new SessionManager(this);
        stationRepository = new StationRepository(this);

        initializeViews();

        bottomNavigationHelper = new BottomNavigationHelper(
                this,
                BottomNavigationHelper.Tab.STATIONS
        );

        setupRecyclerView();

        setupListeners();

        String initialQuery = getIntent().getStringExtra(EXTRA_SEARCH_QUERY);
        if (!TextUtils.isEmpty(initialQuery)) {
            currentQuery = initialQuery.trim();
            etStationSearch.setText(currentQuery);
            etStationSearch.setSelection(currentQuery.length());
            ivStationSearchClear.setVisibility(View.VISIBLE);
        }

        showLoading();
    }

    @Override
    protected void onResume() {

        super.onResume();

        bottomNavigationHelper.onResume();

        if (!requestInProgress && !navigatingToLogin) {

            validateSession(!stationsLoaded);
        }
    }

    @Override
    protected void onPause() {

        bottomNavigationHelper.setNavigationEnabled(false);

        super.onPause();
    }

    /**
     * Initializes screen views.
     */
    private void initializeViews() {

        ivStationBack = findViewById(
                R.id.ivStationBack
        );

        ivStationMessage = findViewById(
                R.id.ivStationMessage
        );

        etStationSearch = findViewById(
                R.id.etStationSearch
        );

        ivStationSearchClear = findViewById(
                R.id.ivStationSearchClear
        );

        tvStationCount = findViewById(
                R.id.tvStationCount
        );

        tvStationMessage = findViewById(
                R.id.tvStationMessage
        );

        rvStations = findViewById(
                R.id.rvStations
        );

        layoutStationLoading = findViewById(
                R.id.layoutStationLoading
        );

        layoutStationMessage = findViewById(
                R.id.layoutStationMessage
        );

        btnStationRetry = findViewById(
                R.id.btnStationRetry
        );
    }

    /**
     * Configures the RecyclerView and station adapter.
     */
    private void setupRecyclerView() {

        stationAdapter = new StationAdapter();

        stationAdapter.setOnStationClickListener(
                this::openStationDetails
        );

        rvStations.setLayoutManager(
                new LinearLayoutManager(this)
        );

        rvStations.setAdapter(stationAdapter);
    }

    /**
     * Opens details for the selected charging station.
     */
    private void openStationDetails(
            ChargingStationResponse station
    ) {

        if (!isActivityAvailable()
                || requestInProgress
                || !stationsLoaded
                || station == null
                || station.getId() == null
                || station.getId() <= 0) {

            return;
        }

        startActivity(
                StationDetailsActivity.createIntent(
                        this,
                        station.getId()
                )
        );
    }

    /**
     * Configures back navigation and retry actions.
     */
    private void setupListeners() {

        ivStationBack.setOnClickListener(
                view -> finish()
        );

        btnStationRetry.setOnClickListener(view -> {

            if (!requestInProgress
                    && !navigatingToLogin) {

                validateSession(true);
            }
        });

        ivStationSearchClear.setOnClickListener(view -> etStationSearch.setText(""));

        etStationSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s == null ? "" : s.toString().trim();
                ivStationSearchClear.setVisibility(currentQuery.isEmpty() ? View.GONE : View.VISIBLE);
                if (stationsLoaded) {
                    applySearchFilter();
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
    }

    /**
     * Validates the encrypted session on a worker thread.
     *
     * Session storage operations must not block the UI.
     */
    private void validateSession(boolean loadStations) {

        if (!isActivityAvailable()
                || requestInProgress) {

            return;
        }

        requestInProgress = true;

        bottomNavigationHelper.setNavigationEnabled(false);

        // Enable navigation after successful USER session validation.
        bottomNavigationHelper.setNavigationEnabled(true);

        if (loadStations) {

            fetchStations();
        }

        sessionExecutor.execute(() -> {

            boolean loggedIn =
                    sessionManager.isLoggedIn();

            String role = loggedIn
                    ? sessionManager.getRole()
                    : null;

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

                    stationAdapter.setStations(null);

                    stationsLoaded = false;

                    showMessage(
                            R.string.station_access_denied,
                            true,
                            false
                    );

                    return;
                }

                if (loadStations) {

                    fetchStations();
                }
            });
        });
    }

    /**
     * Retrieves charging stations asynchronously.
     */
    private void fetchStations() {

        if (!isActivityAvailable()
                || requestInProgress) {

            return;
        }

        cancelStationRequest();

        requestInProgress = true;

        showLoading();

        stationCall =
                stationRepository.getAllStations();

        stationCall.enqueue(
                new Callback<List<ChargingStationResponse>>() {

                    @Override
                    public void onResponse(
                            @NonNull Call<List<ChargingStationResponse>> call,
                            @NonNull Response<List<ChargingStationResponse>> response
                    ) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != stationCall) {

                            return;
                        }

                        stationCall = null;
                        requestInProgress = false;

                        if (response.isSuccessful()) {

                            handleSuccessfulResponse(
                                    response.body()
                            );

                        } else {

                            handleHttpError(response.code());
                        }
                    }

                    @Override
                    public void onFailure(
                            @NonNull Call<List<ChargingStationResponse>> call,
                            @NonNull Throwable throwable
                    ) {

                        if (!isActivityAvailable()
                                || call.isCanceled()
                                || call != stationCall) {

                            return;
                        }

                        stationCall = null;
                        requestInProgress = false;

                        handleNetworkFailure(throwable);
                    }
                });
    }

    /**
     * Handles a successful station API response.
     */
    private void handleSuccessfulResponse(
            List<ChargingStationResponse> stations
    ) {

        if (stations == null) {

            stationsLoaded = false;

            showMessage(
                    R.string.station_invalid_response,
                    true,
                    true
            );

            return;
        }

        allStations.clear();
        for (ChargingStationResponse station : stations) {
            if (station != null) {
                allStations.add(station);
            }
        }

        stationsLoaded = true;
        applySearchFilter();
    }

    private void applySearchFilter() {
        List<ChargingStationResponse> filtered = new ArrayList<>();
        String queryLower = currentQuery.toLowerCase(Locale.ROOT);

        for (ChargingStationResponse station : allStations) {
            if (queryLower.isEmpty() || matchesQuery(station, queryLower)) {
                filtered.add(station);
            }
        }

        stationAdapter.setStations(filtered);
        int stationCount = stationAdapter.getItemCount();

        if (stationCount == 0) {
            if (!currentQuery.isEmpty()) {
                showSearchEmpty(currentQuery);
            } else {
                showMessage(R.string.no_stations_found, false, true);
            }
            return;
        }

        showStationList(stationCount);
    }

    private boolean matchesQuery(ChargingStationResponse station, String queryLower) {
        return containsLower(station.getCpoName(), queryLower)
                || containsLower(station.getLocation(), queryLower)
                || containsLower(station.getCityVillage(), queryLower)
                || containsLower(station.getDistrict(), queryLower)
                || containsLower(station.getState(), queryLower)
                || containsLower(station.getGovtPrivate(), queryLower)
                || containsLower(station.getStatus(), queryLower);
    }

    private boolean containsLower(String value, String queryLower) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(queryLower);
    }

    /**
     * Handles HTTP errors returned by the backend.
     */
    private void handleHttpError(int statusCode) {

        stationsLoaded = false;

        if (statusCode == 401) {

            handleUnauthorized();

        } else if (statusCode == 403) {

            showMessage(
                    R.string.station_access_denied,
                    true,
                    false
            );

        } else {

            showMessage(
                    R.string.station_load_error,
                    true,
                    true
            );
        }
    }

    /**
     * Rechecks the current session after an HTTP 401.
     *
     * AuthInterceptor already clears the rejected session
     * only when its token matches the current token.
     */
    private void handleUnauthorized() {

        bottomNavigationHelper.setNavigationEnabled(false);

        requestInProgress = true;

        sessionExecutor.execute(() -> {

            boolean loggedIn =
                    sessionManager.isLoggedIn();

            String role = loggedIn
                    ? sessionManager.getRole()
                    : null;

            runOnUiThread(() -> {

                if (!isActivityAvailable()) {
                    return;
                }

                requestInProgress = false;

                if (!loggedIn || role == null) {

                    navigateToLogin();

                } else if (!"USER".equals(role)) {

                    showMessage(
                            R.string.station_access_denied,
                            true,
                            false
                    );

                } else {

                    bottomNavigationHelper.setNavigationEnabled(true);

                    // Preserve a potentially newer valid session.
                    showMessage(
                            R.string.station_unauthorized,
                            true,
                            true
                    );
                }
            });
        });
    }

    /**
     * Handles timeout, connectivity and unexpected errors.
     */
    private void handleNetworkFailure(
            Throwable throwable
    ) {

        stationsLoaded = false;

        if (throwable instanceof SocketTimeoutException) {

            showMessage(
                    R.string.api_timeout_error,
                    true,
                    true
            );

        } else if (throwable instanceof IOException) {

            showMessage(
                    R.string.api_network_error,
                    true,
                    true
            );

        } else {

            showMessage(
                    R.string.api_unexpected_error,
                    true,
                    true
            );
        }
    }

    /**
     * Displays the loading state.
     */
    private void showLoading() {

        layoutStationLoading.setVisibility(View.VISIBLE);

        layoutStationMessage.setVisibility(View.GONE);

        rvStations.setVisibility(View.GONE);

        tvStationCount.setVisibility(View.GONE);
    }

    /**
     * Displays the station list and actual record count.
     */
    private void showStationList(int stationCount) {

        layoutStationLoading.setVisibility(View.GONE);

        layoutStationMessage.setVisibility(View.GONE);

        rvStations.setVisibility(View.VISIBLE);

        tvStationCount.setText(
                currentQuery.isEmpty()
                        ? getString(R.string.station_list_count, stationCount)
                        : getString(R.string.station_search_count, stationCount, currentQuery)
        );

        tvStationCount.setVisibility(View.VISIBLE);
    }

    private void showSearchEmpty(String query) {
        layoutStationLoading.setVisibility(View.GONE);
        rvStations.setVisibility(View.GONE);
        tvStationCount.setVisibility(View.GONE);

        layoutStationMessage.setVisibility(View.VISIBLE);
        tvStationMessage.setText(getString(R.string.station_search_empty, query));
        btnStationRetry.setVisibility(View.GONE);
        ivStationMessage.setImageResource(android.R.drawable.ic_dialog_info);
        ivStationMessage.setColorFilter(ContextCompat.getColor(this, R.color.ev_text_secondary));
    }

    /**
     * Displays an empty or error state.
     */
    private void showMessage(
            int messageResId,
            boolean isError,
            boolean showRetry
    ) {

        layoutStationLoading.setVisibility(View.GONE);

        rvStations.setVisibility(View.GONE);

        tvStationCount.setVisibility(View.GONE);

        layoutStationMessage.setVisibility(View.VISIBLE);

        tvStationMessage.setText(messageResId);

        btnStationRetry.setVisibility(
                showRetry ? View.VISIBLE : View.GONE
        );

        ivStationMessage.setImageResource(
                isError
                        ? android.R.drawable.ic_dialog_alert
                        : android.R.drawable.ic_dialog_info
        );

        ivStationMessage.setColorFilter(
                ContextCompat.getColor(
                        this,
                        isError
                                ? R.color.ev_error
                                : R.color.ev_text_secondary
                )
        );
    }

    /**
     * Redirects unauthenticated users to the login screen.
     */
    private void navigateToLogin() {

        if (!isActivityAvailable()) {
            return;
        }

        navigatingToLogin = true;
        bottomNavigationHelper.setNavigationEnabled(false);

        cancelStationRequest();

        stationAdapter.setStations(null);

        Toast.makeText(
                this,
                R.string.station_session_expired,
                Toast.LENGTH_SHORT
        ).show();

        SessionNavigator.navigateToLogin(this);
    }

    /**
     * Checks whether UI updates are still permitted.
     */
    private boolean isActivityAvailable() {

        return !isFinishing()
                && !isDestroyed()
                && !navigatingToLogin;
    }

    /**
     * Cancels the currently active station request.
     */
    private void cancelStationRequest() {

        if (stationCall != null) {

            stationCall.cancel();

            stationCall = null;
        }
    }

    @Override
    protected void onDestroy() {

        cancelStationRequest();

        sessionExecutor.shutdownNow();

        super.onDestroy();
    }
}
