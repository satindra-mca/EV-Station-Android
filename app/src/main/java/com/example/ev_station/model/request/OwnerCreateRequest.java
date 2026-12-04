package com.example.ev_station.model.request;

/**
 * Request payload for creating an OWNER account via POST /api/admin/owners.
 */
public class OwnerCreateRequest {

    private final String name;
    private final String email;
    private final String mobile;
    private final String password;

    public OwnerCreateRequest(
            String name,
            String email,
            String mobile,
            String password
    ) {
        this.name = name;
        this.email = email;
        this.mobile = mobile;
        this.password = password;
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

    public String getPassword() {
        return password;
    }
}
