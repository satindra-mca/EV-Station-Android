package com.example.ev_station.api;

import com.example.ev_station.model.request.ProfileUpdateRequest;
import com.example.ev_station.model.response.ChargingStationResponse;
import com.example.ev_station.model.response.FavouriteStatusResponse;
import com.example.ev_station.model.response.UserResponse;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.DELETE;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.PUT;
import retrofit2.http.Path;

public interface UserApi {

    @GET("api/profile")
    Call<UserResponse> getMyProfile();

    @PUT("api/profile")
    Call<UserResponse> updateMyProfile(@Body ProfileUpdateRequest request);

    @GET("api/favourites")
    Call<List<ChargingStationResponse>> getMyFavourites();

    @GET("api/favourites/{stationId}/status")
    Call<FavouriteStatusResponse> getFavouriteStatus(@Path("stationId") long stationId);

    @POST("api/favourites/{stationId}")
    Call<ChargingStationResponse> addFavourite(@Path("stationId") long stationId);

    @DELETE("api/favourites/{stationId}")
    Call<Void> removeFavourite(@Path("stationId") long stationId);
}
