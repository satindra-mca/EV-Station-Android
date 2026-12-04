package com.example.ev_station.activity;

import android.os.Bundle;
import android.view.View;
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
import com.example.ev_station.repository.UserRepository;
import com.example.ev_station.session.SessionManager;
import com.example.ev_station.utils.SessionNavigator;
import com.google.android.material.button.MaterialButton;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * Displays charging stations bookmarked by the authenticated user.
 */
public class FavouritesActivity extends AppCompatActivity {

    private ImageView ivFavouritesBack;
    private ImageView ivFavouritesMessage;
    private TextView tvFavouritesCount;
    private TextView tvFavouritesMessage;
    private RecyclerView rvFavourites;
    private LinearLayout layoutFavouritesLoading;
    private LinearLayout layoutFavouritesMessage;
    private MaterialButton btnFavouritesRetry;

    private StationAdapter stationAdapter;
    private UserRepository userRepository;
    private SessionManager sessionManager;

    private Call<List<ChargingStationResponse>> favouritesCall;

    private final ExecutorService sessionExecutor = Executors.newSingleThreadExecutor();

    private boolean requestInProgress = false;
    private boolean navigatingToLogin = false;
    private boolean favouritesLoaded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_favourites);

        sessionManager = new SessionManager(this);
        userRepository = new UserRepository(this);

        initializeViews();
        setupRecyclerView();
        setupListeners();
        showLoading();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!requestInProgress && !navigatingToLogin) {
            validateSessionAndLoad();
        }
    }

    private void initializeViews() {
        ivFavouritesBack = findViewById(R.id.ivFavouritesBack);
        ivFavouritesMessage = findViewById(R.id.ivFavouritesMessage);
        tvFavouritesCount = findViewById(R.id.tvFavouritesCount);
        tvFavouritesMessage = findViewById(R.id.tvFavouritesMessage);
        rvFavourites = findViewById(R.id.rvFavourites);
        layoutFavouritesLoading = findViewById(R.id.layoutFavouritesLoading);
        layoutFavouritesMessage = findViewById(R.id.layoutFavouritesMessage);
        btnFavouritesRetry = findViewById(R.id.btnFavouritesRetry);
    }

    private void setupRecyclerView() {
        stationAdapter = new StationAdapter();
        stationAdapter.setOnStationClickListener(this::openStationDetails);
        rvFavourites.setLayoutManager(new LinearLayoutManager(this));
        rvFavourites.setAdapter(stationAdapter);
    }

    private void setupListeners() {
        ivFavouritesBack.setOnClickListener(view -> finish());
        btnFavouritesRetry.setOnClickListener(view -> {
            if (!requestInProgress && !navigatingToLogin) {
                validateSessionAndLoad();
            }
        });
    }

    private void openStationDetails(ChargingStationResponse station) {
        if (!isActivityAvailable()
                || requestInProgress
                || !favouritesLoaded
                || station == null
                || station.getId() == null
                || station.getId() <= 0) {
            return;
        }
        startActivity(StationDetailsActivity.createIntent(this, station.getId()));
    }

    private void validateSessionAndLoad() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        requestInProgress = true;
        if (!favouritesLoaded) {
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
                    stationAdapter.setStations(null);
                    favouritesLoaded = false;
                    showMessage(R.string.station_access_denied, true, false);
                    return;
                }

                fetchFavourites();
            });
        });
    }

    private void fetchFavourites() {
        if (!isActivityAvailable() || requestInProgress) {
            return;
        }

        cancelFavouritesRequest();
        requestInProgress = true;
        if (!favouritesLoaded) {
            showLoading();
        }

        favouritesCall = userRepository.getMyFavourites();
        favouritesCall.enqueue(new Callback<List<ChargingStationResponse>>() {
            @Override
            public void onResponse(
                    @NonNull Call<List<ChargingStationResponse>> call,
                    @NonNull Response<List<ChargingStationResponse>> response) {
                if (!isActivityAvailable() || call.isCanceled() || call != favouritesCall) {
                    return;
                }
                favouritesCall = null;
                requestInProgress = false;

                if (response.isSuccessful()) {
                    handleSuccess(response.body());
                } else {
                    handleHttpError(response.code());
                }
            }

            @Override
            public void onFailure(
                    @NonNull Call<List<ChargingStationResponse>> call,
                    @NonNull Throwable throwable) {
                if (!isActivityAvailable() || call.isCanceled() || call != favouritesCall) {
                    return;
                }
                favouritesCall = null;
                requestInProgress = false;
                favouritesLoaded = false;

                if (throwable instanceof SocketTimeoutException) {
                    showMessage(R.string.api_timeout_error, true, true);
                } else if (throwable instanceof IOException) {
                    showMessage(R.string.api_network_error, true, true);
                } else {
                    showMessage(R.string.favourites_load_error, true, true);
                }
            }
        });
    }

    private void handleSuccess(List<ChargingStationResponse> stations) {
        if (stations == null) {
            favouritesLoaded = false;
            showMessage(R.string.favourites_invalid_response, true, true);
            return;
        }

        stationAdapter.setStations(stations);
        favouritesLoaded = true;

        int count = stationAdapter.getItemCount();
        if (count == 0) {
            showMessage(R.string.favourites_empty, false, true);
            return;
        }

        tvFavouritesCount.setText(count == 1
                ? getString(R.string.favourites_count_single)
                : getString(R.string.favourites_count_multiple, count));
        tvFavouritesCount.setVisibility(View.VISIBLE);
        rvFavourites.setVisibility(View.VISIBLE);
        layoutFavouritesLoading.setVisibility(View.GONE);
        layoutFavouritesMessage.setVisibility(View.GONE);
    }

    private void handleHttpError(int statusCode) {
        favouritesLoaded = false;
        if (statusCode == 401) {
            handleUnauthorized();
        } else if (statusCode == 403) {
            showMessage(R.string.station_access_denied, true, false);
        } else {
            showMessage(R.string.favourites_load_error, true, true);
        }
    }

    private void handleUnauthorized() {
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
                    showMessage(R.string.station_access_denied, true, false);
                } else {
                    showMessage(R.string.favourites_load_error, true, true);
                }
            });
        });
    }

    private void showLoading() {
        tvFavouritesCount.setVisibility(View.GONE);
        rvFavourites.setVisibility(View.GONE);
        layoutFavouritesMessage.setVisibility(View.GONE);
        layoutFavouritesLoading.setVisibility(View.VISIBLE);
    }

    private void showMessage(int messageResId, boolean isError, boolean showRetry) {
        tvFavouritesCount.setVisibility(View.GONE);
        rvFavourites.setVisibility(View.GONE);
        layoutFavouritesLoading.setVisibility(View.GONE);

        tvFavouritesMessage.setText(messageResId);
        int tint = ContextCompat.getColor(this, isError ? R.color.ev_error : R.color.ev_text_secondary);
        ivFavouritesMessage.setImageResource(isError
                ? android.R.drawable.ic_dialog_alert
                : R.drawable.ic_favorite_border);
        ivFavouritesMessage.setColorFilter(tint);
        btnFavouritesRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
        layoutFavouritesMessage.setVisibility(View.VISIBLE);
    }

    private void navigateToLogin() {
        if (!isActivityAvailable()) {
            return;
        }
        navigatingToLogin = true;
        cancelFavouritesRequest();
        stationAdapter.setStations(null);
        Toast.makeText(this, R.string.station_session_expired, Toast.LENGTH_SHORT).show();
        SessionNavigator.navigateToLogin(this);
    }

    private boolean isActivityAvailable() {
        return !isFinishing() && !isDestroyed() && !navigatingToLogin;
    }

    private void cancelFavouritesRequest() {
        if (favouritesCall != null) {
            favouritesCall.cancel();
            favouritesCall = null;
        }
    }

    @Override
    protected void onDestroy() {
        cancelFavouritesRequest();
        sessionExecutor.shutdownNow();
        super.onDestroy();
    }
}
