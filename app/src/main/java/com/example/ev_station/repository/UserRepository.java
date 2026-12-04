package com.example.ev_station.repository;

import android.content.Context;

import com.example.ev_station.api.ApiClient;
import com.example.ev_station.api.UserApi;
import com.example.ev_station.model.request.ProfileUpdateRequest;
import com.example.ev_station.model.response.ChargingStationResponse;
import com.example.ev_station.model.response.FavouriteStatusResponse;
import com.example.ev_station.model.response.UserResponse;

import java.util.List;

import retrofit2.Call;

public class UserRepository {

    private final UserApi userApi;

    public UserRepository(Context context) {
        this.userApi = ApiClient.getClient(context).create(UserApi.class);
    }

    public Call<UserResponse> getMyProfile() {
        return userApi.getMyProfile();
    }

    public Call<UserResponse> updateMyProfile(ProfileUpdateRequest request) {
        return userApi.updateMyProfile(request);
    }

    public Call<List<ChargingStationResponse>> getMyFavourites() {
        return userApi.getMyFavourites();
    }

    public Call<FavouriteStatusResponse> getFavouriteStatus(long stationId) {
        return userApi.getFavouriteStatus(stationId);
    }

    public Call<ChargingStationResponse> addFavourite(long stationId) {
        return userApi.addFavourite(stationId);
    }

    public Call<Void> removeFavourite(long stationId) {
        return userApi.removeFavourite(stationId);
    }
}
