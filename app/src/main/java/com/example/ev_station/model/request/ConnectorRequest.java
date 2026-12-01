package com.example.ev_station.model.request;

/**
 * Request payload for creating or updating an owner connector.
 */
public class ConnectorRequest {

    private final Integer connectorNumber;
    private final String status;
    private final Long chargerId;

    public ConnectorRequest(
            Integer connectorNumber,
            String status,
            Long chargerId
    ) {
        this.connectorNumber = connectorNumber;
        this.status = status;
        this.chargerId = chargerId;
    }

    public Integer getConnectorNumber() {
        return connectorNumber;
    }

    public String getStatus() {
        return status;
    }

    public Long getChargerId() {
        return chargerId;
    }
}
