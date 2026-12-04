package com.example.ev_station.model.response;

/**
 * Represents a station owner and optional assigned station summary
 * returned by GET /api/admin/owners.
 */
public class AdminOwnerResponse {

    private Long id;
    private String name;
    private String email;
    private String mobile;
    private String role;
    private Long stationId;
    private String stationName;
    private String stationCity;

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getMobile() {
        return mobile;
    }

    public String getRole() {
        return role;
    }

    public Long getStationId() {
        return stationId;
    }

    public String getStationName() {
        return stationName;
    }

    public String getStationCity() {
        return stationCity;
    }
}
