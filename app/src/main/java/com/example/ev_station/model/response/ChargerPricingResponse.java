package com.example.ev_station.model.response;

import java.math.BigDecimal;

/**
 * Represents a configured charger type and its backend-authoritative
 * price per kWh returned by GET /api/owner/charger-pricing.
 */
public class ChargerPricingResponse {

    private Long id;
    private String chargerType;
    private BigDecimal pricePerKwh;

    public Long getId() {
        return id;
    }

    public String getChargerType() {
        return chargerType;
    }

    public BigDecimal getPricePerKwh() {
        return pricePerKwh;
    }
}
