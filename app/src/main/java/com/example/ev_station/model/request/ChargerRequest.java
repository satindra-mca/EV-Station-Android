package com.example.ev_station.model.request;

/**
 * Request payload for creating or updating an owner charger.
 *
 * The backend derives the station assignment and price per kWh
 * on the server from the authenticated owner and charger type.
 */
public class ChargerRequest {

    private final String chargerType;
    private final String chargerRating;
    private final String connectorRating;
    private final Integer noOfConnector;
    private final Long chargingStationId;

    public ChargerRequest(
            String chargerType,
            String chargerRating,
            String connectorRating,
            Integer noOfConnector
    ) {
        this(chargerType, chargerRating, connectorRating, noOfConnector, null);
    }

    public ChargerRequest(
            String chargerType,
            String chargerRating,
            String connectorRating,
            Integer noOfConnector,
            Long chargingStationId
    ) {
        this.chargerType = chargerType;
        this.chargerRating = chargerRating;
        this.connectorRating = connectorRating;
        this.noOfConnector = noOfConnector;
        this.chargingStationId = chargingStationId;
    }

    public String getChargerType() {
        return chargerType;
    }

    public String getChargerRating() {
        return chargerRating;
    }

    public String getConnectorRating() {
        return connectorRating;
    }

    public Integer getNoOfConnector() {
        return noOfConnector;
    }

    public Long getChargingStationId() {
        return chargingStationId;
    }
}
