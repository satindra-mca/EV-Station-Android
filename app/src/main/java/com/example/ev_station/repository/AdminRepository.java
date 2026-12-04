package com.example.ev_station.repository;

import android.content.Context;

import com.example.ev_station.api.AdminApi;
import com.example.ev_station.api.ApiClient;
import com.example.ev_station.model.request.ChargerRequest;
import com.example.ev_station.model.request.ChargingStationRequest;
import com.example.ev_station.model.request.ConnectorRequest;
import com.example.ev_station.model.request.OwnerCreateRequest;
import com.example.ev_station.model.request.UserCreateRequest;
import com.example.ev_station.model.response.AdminDashboardResponse;
import com.example.ev_station.model.response.AdminOwnerResponse;
import com.example.ev_station.model.response.ChargerPricingResponse;
import com.example.ev_station.model.response.ChargerResponse;
import com.example.ev_station.model.response.ChargingStationResponse;
import com.example.ev_station.model.response.ConnectorResponse;
import com.example.ev_station.model.response.UserResponse;

import java.util.List;

import okhttp3.ResponseBody;
import retrofit2.Call;

/**
 * Repository responsible for admin dashboard, user, owner,
 * station, charger and connector data operations.
 */
public class AdminRepository {

    private final AdminApi adminApi;

    public AdminRepository(Context context) {
        adminApi = ApiClient
                .getClient(context.getApplicationContext())
                .create(AdminApi.class);
    }

    public Call<AdminDashboardResponse> getDashboardStats() {
        return adminApi.getDashboardStats();
    }

    public Call<List<ChargerPricingResponse>> getAdminChargerPricing() {
        return adminApi.getAdminChargerPricing();
    }

    public Call<List<UserResponse>> getAllUsers() {
        return adminApi.getAllUsers();
    }

    public Call<UserResponse> createUser(UserCreateRequest request) {
        return adminApi.createUser(request);
    }

    public Call<Void> deleteUser(Long userId) {
        return adminApi.deleteUser(userId);
    }

    public Call<List<AdminOwnerResponse>> getAllOwners() {
        return adminApi.getAllOwners();
    }

    public Call<UserResponse> createOwner(OwnerCreateRequest request) {
        return adminApi.createOwner(request);
    }

    public Call<ResponseBody> assignStationToOwner(
            Long ownerId,
            Long stationId
    ) {
        return adminApi.assignStationToOwner(ownerId, stationId);
    }

    public Call<Void> unassignStationFromOwner(Long ownerId) {
        return adminApi.unassignStationFromOwner(ownerId);
    }

    public Call<List<ChargingStationResponse>> getAllStations() {
        return adminApi.getAllStations();
    }

    public Call<ChargingStationResponse> createStation(
            ChargingStationRequest request
    ) {
        return adminApi.createStation(request);
    }

    public Call<ChargingStationResponse> updateStation(
            Long stationId,
            ChargingStationRequest request
    ) {
        return adminApi.updateStation(stationId, request);
    }

    public Call<Void> deleteStation(Long stationId) {
        return adminApi.deleteStation(stationId);
    }

    public Call<List<ChargerResponse>> getChargersByStationId(Long stationId) {
        return adminApi.getChargersByStationId(stationId);
    }

    public Call<ChargerResponse> createCharger(ChargerRequest request) {
        return adminApi.createCharger(request);
    }

    public Call<ChargerResponse> updateCharger(
            Long chargerId,
            ChargerRequest request
    ) {
        return adminApi.updateCharger(chargerId, request);
    }

    public Call<Void> deleteCharger(Long chargerId) {
        return adminApi.deleteCharger(chargerId);
    }

    public Call<List<ConnectorResponse>> getConnectorsByChargerId(
            Long chargerId
    ) {
        return adminApi.getConnectorsByChargerId(chargerId);
    }

    public Call<ConnectorResponse> createConnector(ConnectorRequest request) {
        return adminApi.createConnector(request);
    }

    public Call<ConnectorResponse> updateConnector(
            Long connectorId,
            ConnectorRequest request
    ) {
        return adminApi.updateConnector(connectorId, request);
    }

    public Call<Void> deleteConnector(Long connectorId) {
        return adminApi.deleteConnector(connectorId);
    }
}
