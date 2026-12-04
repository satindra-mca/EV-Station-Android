package com.example.ev_station.model.request;

public class ProfileUpdateRequest {

    private final String name;
    private final String mobile;

    public ProfileUpdateRequest(String name, String mobile) {
        this.name = name;
        this.mobile = mobile;
    }

    public String getName() {
        return name;
    }

    public String getMobile() {
        return mobile;
    }
}
