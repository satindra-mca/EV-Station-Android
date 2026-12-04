package com.example.ev_station.model.request;

/**
 * Request payload for creating or updating a charging station.
 */
public class ChargingStationRequest {

    private final String cpoName;
    private final String govtPrivate;
    private final String state;
    private final String district;
    private final String cityVillage;
    private final String location;
    private final Double latitude;
    private final Double longitude;
    private final String status;

    public ChargingStationRequest(
            String cpoName,
            String govtPrivate,
            String state,
            String district,
            String cityVillage,
            String location,
            Double latitude,
            Double longitude,
            String status
    ) {
        this.cpoName = cpoName;
        this.govtPrivate = govtPrivate;
        this.state = state;
        this.district = district;
        this.cityVillage = cityVillage;
        this.location = location;
        this.latitude = latitude;
        this.longitude = longitude;
        this.status = status;
    }

    public String getCpoName() {
        return cpoName;
    }

    public String getGovtPrivate() {
        return govtPrivate;
    }

    public String getState() {
        return state;
    }

    public String getDistrict() {
        return district;
    }

    public String getCityVillage() {
        return cityVillage;
    }

    public String getLocation() {
        return location;
    }

    public Double getLatitude() {
        return latitude;
    }

    public Double getLongitude() {
        return longitude;
    }

    public String getStatus() {
        return status;
    }
}
