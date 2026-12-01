package com.example.ev_station.api;

import com.example.ev_station.model.request.ChargerRequest;
import com.example.ev_station.model.request.ConnectorRequest;
import com.example.ev_station.model.response.BookingHistoryResponse;
import com.example.ev_station.model.response.ChargerPricingResponse;
import com.example.ev_station.model.response.ChargerResponse;
import com.example.ev_station.model.response.ChargingStationResponse;
import com.example.ev_station.model.response.ConnectorResponse;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;

/**
 * Defines REST API endpoints for authenticated OWNER operations.
 */
public interface OwnerApi {

    /**
     * Retrieves the charging station assigned to the logged-in owner.
     */
    @GET("api/owner/station")
    Call<ChargingStationResponse> getOwnerStation();

    /**
     * Retrieves configured charger types and server-side prices per kWh.
     */
    @GET("api/owner/charger-pricing")
    Call<List<ChargerPricingResponse>> getOwnerChargerPricing();

    /**
     * Retrieves all chargers belonging to the logged-in owner's station.
     */
    @GET("api/owner/chargers")
    Call<List<ChargerResponse>> getOwnerChargers();

    /**
     * Creates a new charger in the logged-in owner's assigned station.
     */
    @POST("api/owner/chargers")
    Call<ChargerResponse> createCharger(@Body ChargerRequest request);

    /**
     * Updates an existing charger belonging to the logged-in owner's station.
     */
    @PUT("api/owner/chargers/{id}")
    Call<ChargerResponse> updateCharger(
            @Path("id") Long chargerId,
            @Body ChargerRequest request
    );

    /**
     * Deletes a charger belonging to the logged-in owner's station.
     */
    @DELETE("api/owner/chargers/{id}")
    Call<Void> deleteCharger(@Path("id") Long chargerId);

    /**
     * Retrieves all connectors belonging to the logged-in owner's station.
     */
    @GET("api/owner/connectors")
    Call<List<ConnectorResponse>> getOwnerConnectors();

    /**
     * Creates a new connector on an owned charger.
     */
    @POST("api/owner/connectors")
    Call<ConnectorResponse> createConnector(@Body ConnectorRequest request);

    /**
     * Updates an existing connector belonging to the logged-in owner's station.
     */
    @PUT("api/owner/connectors/{id}")
    Call<ConnectorResponse> updateConnector(
            @Path("id") Long connectorId,
            @Body ConnectorRequest request
    );

    /**
     * Deletes a connector belonging to the logged-in owner's station.
     */
    @DELETE("api/owner/connectors/{id}")
    Call<Void> deleteConnector(@Path("id") Long connectorId);

    /**
     * Retrieves today's bookings for the logged-in owner's station.
     */
    @GET("api/owner/bookings/today")
    Call<List<BookingHistoryResponse>> getTodayBookings();

    /**
     * Retrieves tomorrow's bookings for the logged-in owner's station.
     */
    @GET("api/owner/bookings/tomorrow")
    Call<List<BookingHistoryResponse>> getTomorrowBookings();
}
