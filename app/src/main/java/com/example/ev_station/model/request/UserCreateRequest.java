package com.example.ev_station.model.request;

/**
 * Request payload for creating a USER account via POST /api/users.
 */
public class UserCreateRequest {

    private final String name;
    private final String email;
    private final String password;
    private final String mobile;

    public UserCreateRequest(
            String name,
            String email,
            String password,
            String mobile
    ) {
        this.name = name;
        this.email = email;
        this.password = password;
        this.mobile = mobile;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }

    public String getPassword() {
        return password;
    }

    public String getMobile() {
        return mobile;
    }
}
