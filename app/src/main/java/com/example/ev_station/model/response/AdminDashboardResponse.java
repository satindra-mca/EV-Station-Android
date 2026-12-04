package com.example.ev_station.model.response;

/**
 * Represents system-wide counts returned by GET /api/admin/dashboard.
 */
public class AdminDashboardResponse {

    private Long totalAccounts;
    private Long totalUsers;
    private Long totalOwners;
    private Long totalAdmins;
    private Long totalStations;
    private Long assignedStations;
    private Long totalChargers;
    private Long totalConnectors;
    private Long totalBookings;
    private Long todayBookings;

    public Long getTotalAccounts() {
        return totalAccounts;
    }

    public Long getTotalUsers() {
        return totalUsers;
    }

    public Long getTotalOwners() {
        return totalOwners;
    }

    public Long getTotalAdmins() {
        return totalAdmins;
    }

    public Long getTotalStations() {
        return totalStations;
    }

    public Long getAssignedStations() {
        return assignedStations;
    }

    public Long getTotalChargers() {
        return totalChargers;
    }

    public Long getTotalConnectors() {
        return totalConnectors;
    }

    public Long getTotalBookings() {
        return totalBookings;
    }

    public Long getTodayBookings() {
        return todayBookings;
    }
}
