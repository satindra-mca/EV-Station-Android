package com.example.ev_station.repository;

import android.content.Context;

import com.example.ev_station.api.ApiClient;
import com.example.ev_station.api.OwnerApi;
import com.example.ev_station.model.request.ChargerRequest;
import com.example.ev_station.model.request.ConnectorRequest;
import com.example.ev_station.model.response.BookingHistoryResponse;
import com.example.ev_station.model.response.ChargerPricingResponse;
import com.example.ev_station.model.response.ChargerResponse;
import com.example.ev_station.model.response.ChargingStationResponse;
import com.example.ev_station.model.response.ConnectorResponse;

import java.util.List;

import retrofit2.Call;

/**
 * Repository responsible for owner station, charger, connector
 * and booking data operations.
 */
public class OwnerRepository {

    private final OwnerApi ownerApi;

    public OwnerRepository(Context context) {
        ownerApi = ApiClient
                .getClient(context.getApplicationContext())
                .create(OwnerApi.class);
    }

    public Call<ChargingStationResponse> getOwnerStation() {
        return ownerApi.getOwnerStation();
    }

    public Call<List<ChargerPricingResponse>> getOwnerChargerPricing() {
        return ownerApi.getOwnerChargerPricing();
    }

    public Call<List<ChargerResponse>> getOwnerChargers() {
        return ownerApi.getOwnerChargers();
    }

    public Call<ChargerResponse> createCharger(ChargerRequest request) {
        return ownerApi.createCharger(request);
    }

    public Call<ChargerResponse> updateCharger(
            Long chargerId,
            ChargerRequest request
    ) {
        return ownerApi.updateCharger(chargerId, request);
    }

    public Call<Void> deleteCharger(Long chargerId) {
        return ownerApi.deleteCharger(chargerId);
    }

    public Call<List<ConnectorResponse>> getOwnerConnectors() {
        return ownerApi.getOwnerConnectors();
    }

    public Call<ConnectorResponse> createConnector(ConnectorRequest request) {
        return ownerApi.createConnector(request);
    }

    public Call<ConnectorResponse> updateConnector(
            Long connectorId,
            ConnectorRequest request
    ) {
        return ownerApi.updateConnector(connectorId, request);
    }

    public Call<Void> deleteConnector(Long connectorId) {
        return ownerApi.deleteConnector(connectorId);
    }

    public Call<List<BookingHistoryResponse>> getTodayBookings() {
        return ownerApi.getTodayBookings();
    }

    public Call<List<BookingHistoryResponse>> getTomorrowBookings() {
        return ownerApi.getTomorrowBookings();
    }
}
