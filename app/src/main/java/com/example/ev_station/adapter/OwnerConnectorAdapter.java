package com.example.ev_station.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ev_station.R;
import com.example.ev_station.model.response.ChargerResponse;
import com.example.ev_station.model.response.ConnectorResponse;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Displays owner station connectors with Edit and Delete actions.
 */
public class OwnerConnectorAdapter
        extends RecyclerView.Adapter<OwnerConnectorAdapter.OwnerConnectorViewHolder> {

    public interface OnConnectorActionListener {
        void onEditConnector(ConnectorResponse connector);
        void onDeleteConnector(ConnectorResponse connector);
    }

    private final List<ConnectorResponse> connectors = new ArrayList<>();
    private final Map<Long, ChargerResponse> chargerMap = new HashMap<>();
    private OnConnectorActionListener actionListener;
    private boolean actionsEnabled = true;

    public void setOnConnectorActionListener(
            OnConnectorActionListener listener
    ) {
        this.actionListener = listener;
    }

    public void setActionsEnabled(boolean enabled) {
        this.actionsEnabled = enabled;
        notifyDataSetChanged();
    }

    public void setData(
            List<ConnectorResponse> newConnectors,
            Map<Long, ChargerResponse> chargersById
    ) {
        connectors.clear();
        if (newConnectors != null) {
            for (ConnectorResponse connector : newConnectors) {
                if (connector != null) {
                    connectors.add(connector);
                }
            }
        }

        chargerMap.clear();
        if (chargersById != null) {
            chargerMap.putAll(chargersById);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public OwnerConnectorViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater
                .from(parent.getContext())
                .inflate(
                        R.layout.item_owner_connector,
                        parent,
                        false
                );
        return new OwnerConnectorViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull OwnerConnectorViewHolder holder,
            int position
    ) {
        ConnectorResponse connector = connectors.get(position);
        Context context = holder.itemView.getContext();

        if (connector.getConnectorNumber() != null) {
            holder.tvConnectorNumber.setText(
                    context.getString(
                            R.string.connector_number_format,
                            connector.getConnectorNumber()
                    )
            );
        } else {
            holder.tvConnectorNumber.setText(
                    context.getString(R.string.station_details_unknown)
            );
        }

        bindStatus(holder.tvConnectorStatus, connector.getStatus(), context);
        holder.tvOwnerConnectorCharger.setText(
                buildChargerLabel(connector.getChargerId(), context)
        );

        boolean valid = connector.getId() != null && connector.getId() > 0;
        holder.btnEdit.setEnabled(actionsEnabled && valid);
        holder.btnDelete.setEnabled(actionsEnabled && valid);

        holder.btnEdit.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onEditConnector(connectors.get(pos));
            }
        });

        holder.btnDelete.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onDeleteConnector(connectors.get(pos));
            }
        });
    }

    private String buildChargerLabel(Long chargerId, Context context) {
        if (chargerId == null || chargerId <= 0) {
            return context.getString(R.string.station_details_unknown);
        }
        ChargerResponse charger = chargerMap.get(chargerId);
        if (charger != null
                && charger.getChargerType() != null
                && !charger.getChargerType().trim().isEmpty()) {
            return context.getString(
                    R.string.owner_connector_charger_label,
                    charger.getChargerType().trim(),
                    chargerId
            );
        }
        return context.getString(
                R.string.owner_connector_charger_fallback,
                chargerId
        );
    }

    private void bindStatus(
            TextView view,
            String rawStatus,
            Context context
    ) {
        String normalized = rawStatus == null
                ? ""
                : rawStatus.trim().toUpperCase(Locale.ROOT);

        if (normalized.isEmpty()) {
            view.setText(context.getString(R.string.station_details_unknown));
            view.setTextColor(
                    ContextCompat.getColor(context, R.color.ev_text_secondary)
            );
            return;
        }

        view.setText(normalized);

        int colorRes;
        if ("AVAILABLE".equals(normalized)) {
            colorRes = R.color.ev_success;
        } else if ("OCCUPIED".equals(normalized)) {
            colorRes = R.color.ev_warning;
        } else {
            colorRes = R.color.ev_error;
        }
        view.setTextColor(ContextCompat.getColor(context, colorRes));
    }

    @Override
    public int getItemCount() {
        return connectors.size();
    }

    static class OwnerConnectorViewHolder extends RecyclerView.ViewHolder {

        final TextView tvConnectorNumber;
        final TextView tvConnectorStatus;
        final TextView tvOwnerConnectorCharger;
        final MaterialButton btnEdit;
        final MaterialButton btnDelete;

        OwnerConnectorViewHolder(@NonNull View itemView) {
            super(itemView);
            tvConnectorNumber = itemView.findViewById(R.id.tvOwnerConnectorNumber);
            tvConnectorStatus = itemView.findViewById(R.id.tvOwnerConnectorStatus);
            tvOwnerConnectorCharger = itemView.findViewById(R.id.tvOwnerConnectorCharger);
            btnEdit = itemView.findViewById(R.id.btnEditOwnerConnector);
            btnDelete = itemView.findViewById(R.id.btnDeleteOwnerConnector);
        }
    }
}
