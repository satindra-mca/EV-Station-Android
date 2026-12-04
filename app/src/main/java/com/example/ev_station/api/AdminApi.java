package com.example.ev_station.api;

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
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;
import retrofit2.http.Query;

/**
 * Defines REST API endpoints for authenticated ADMIN operations.
 */
public interface AdminApi {

    @GET("api/admin/dashboard")
    Call<AdminDashboardResponse> getDashboardStats();

    @GET("api/admin/charger-pricing")
    Call<List<ChargerPricingResponse>> getAdminChargerPricing();

    // User management
    @GET("api/users")
    Call<List<UserResponse>> getAllUsers();

    @POST("api/users")
    Call<UserResponse> createUser(@Body UserCreateRequest request);

    @DELETE("api/users/{id}")
    Call<Void> deleteUser(@Path("id") Long userId);

    // Owner management & station assignment
    @GET("api/admin/owners")
    Call<List<AdminOwnerResponse>> getAllOwners();

    @POST("api/admin/owners")
    Call<UserResponse> createOwner(@Body OwnerCreateRequest request);

    @PUT("api/admin/owners/{ownerId}/station/{stationId}")
    Call<ResponseBody> assignStationToOwner(
            @Path("ownerId") Long ownerId,
            @Path("stationId") Long stationId
    );

    @DELETE("api/admin/owners/{ownerId}/station")
    Call<Void> unassignStationFromOwner(@Path("ownerId") Long ownerId);

    // Station management
    @GET("api/stations")
    Call<List<ChargingStationResponse>> getAllStations();

    @POST("api/stations")
    Call<ChargingStationResponse> createStation(
            @Body ChargingStationRequest request
    );

    @PUT("api/stations/{id}")
    Call<ChargingStationResponse> updateStation(
            @Path("id") Long stationId,
            @Body ChargingStationRequest request
    );

    @DELETE("api/stations/{id}")
    Call<Void> deleteStation(@Path("id") Long stationId);

    // Charger management
    @GET("api/chargers")
    Call<List<ChargerResponse>> getChargersByStationId(
            @Query("stationId") Long stationId
    );

    @POST("api/chargers")
    Call<ChargerResponse> createCharger(@Body ChargerRequest request);

    @PUT("api/chargers/{id}")
    Call<ChargerResponse> updateCharger(
            @Path("id") Long chargerId,
            @Body ChargerRequest request
    );

    @DELETE("api/chargers/{id}")
    Call<Void> deleteCharger(@Path("id") Long chargerId);

    // Connector management
    @GET("api/connectors")
    Call<List<ConnectorResponse>> getConnectorsByChargerId(
            @Query("chargerId") Long chargerId
    );

    @POST("api/connectors")
    Call<ConnectorResponse> createConnector(@Body ConnectorRequest request);

    @PUT("api/connectors/{id}")
    Call<ConnectorResponse> updateConnector(
            @Path("id") Long connectorId,
            @Body ConnectorRequest request
    );

    @DELETE("api/connectors/{id}")
    Call<Void> deleteConnector(@Path("id") Long connectorId);
}
