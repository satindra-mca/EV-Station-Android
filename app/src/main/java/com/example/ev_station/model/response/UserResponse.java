package com.example.ev_station.model.response;

/**
 * Represents a user account returned by /api/users or /api/profile.
 */
public class UserResponse {

    private Long id;
    private String name;
    private String email;
    private String mobile;
    private String role;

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
}
