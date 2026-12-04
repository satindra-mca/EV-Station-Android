package com.example.ev_station.adapter;

import android.content.Context;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ev_station.R;
import com.example.ev_station.model.response.ChargingStationResponse;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Displays charging stations in Admin Station Management with Edit,
 * Chargers shortcut and Delete actions.
 */
public class AdminStationAdapter
        extends RecyclerView.Adapter<AdminStationAdapter.ViewHolder> {

    public interface OnStationActionListener {
        void onEditStation(ChargingStationResponse station);
        void onManageChargers(ChargingStationResponse station);
        void onDeleteStation(ChargingStationResponse station);
    }

    private final List<ChargingStationResponse> stations = new ArrayList<>();
    private OnStationActionListener actionListener;
    private boolean actionsEnabled = true;

    public void setOnStationActionListener(OnStationActionListener listener) {
        this.actionListener = listener;
    }

    public void setActionsEnabled(boolean enabled) {
        this.actionsEnabled = enabled;
        notifyDataSetChanged();
    }

    public void setStations(List<ChargingStationResponse> newStations) {
        stations.clear();
        if (newStations != null) {
            for (ChargingStationResponse station : newStations) {
                if (station != null) {
                    stations.add(station);
                }
            }
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater
                .from(parent.getContext())
                .inflate(R.layout.item_admin_station, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ViewHolder holder,
            int position
    ) {
        ChargingStationResponse station = stations.get(position);
        Context context = holder.itemView.getContext();
        String unknown = context.getString(R.string.station_details_unknown);

        holder.tvName.setText(safeText(station.getCpoName(), unknown));

        String status = safeText(station.getStatus(), "").toUpperCase(Locale.ROOT);
        holder.tvStatus.setText(status.isEmpty() ? unknown : status);
        int statusColor = "ACTIVE".equals(status)
                ? R.color.ev_success
                : R.color.ev_error;
        holder.tvStatus.setTextColor(
                ContextCompat.getColor(context, statusColor)
        );

        long id = station.getId() != null ? station.getId() : 0L;
        holder.tvMeta.setText(
                context.getString(
                        R.string.owner_station_id_meta,
                        id,
                        safeText(station.getGovtPrivate(), unknown)
                )
        );

        holder.tvAddress.setText(buildAddress(station, unknown));

        if (station.getOwnerId() != null && station.getOwnerId() > 0) {
            String ownerLabel = safeText(
                    station.getOwnerName(),
                    "#" + station.getOwnerId()
            );
            holder.tvOwner.setText(
                    context.getString(
                            R.string.admin_station_owner_assigned,
                            ownerLabel
                    )
            );
            holder.tvOwner.setTextColor(
                    ContextCompat.getColor(context, R.color.ev_secondary)
            );
        } else {
            holder.tvOwner.setText(R.string.admin_station_owner_unassigned);
            holder.tvOwner.setTextColor(
                    ContextCompat.getColor(context, R.color.ev_text_secondary)
            );
        }

        boolean valid = station.getId() != null && station.getId() > 0;
        holder.btnEdit.setEnabled(actionsEnabled && valid);
        holder.btnChargers.setEnabled(actionsEnabled && valid);
        holder.btnDelete.setEnabled(actionsEnabled && valid);

        holder.btnEdit.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onEditStation(stations.get(pos));
            }
        });
        holder.btnChargers.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onManageChargers(stations.get(pos));
            }
        });
        holder.btnDelete.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onDeleteStation(stations.get(pos));
            }
        });
    }

    private String buildAddress(
            ChargingStationResponse station,
            String fallback
    ) {
        List<String> parts = new ArrayList<>();
        addPart(parts, station.getLocation());
        addPart(parts, station.getCityVillage());
        addPart(parts, station.getDistrict());
        addPart(parts, station.getState());
        return parts.isEmpty() ? fallback : TextUtils.join(", ", parts);
    }

    private void addPart(List<String> parts, String value) {
        if (value == null) {
            return;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        String lower = trimmed.toLowerCase(Locale.ROOT);
        for (String existing : parts) {
            if (existing.toLowerCase(Locale.ROOT).contains(lower)) {
                return;
            }
        }
        parts.add(trimmed);
    }

    private String safeText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    @Override
    public int getItemCount() {
        return stations.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {

        final TextView tvName;
        final TextView tvStatus;
        final TextView tvMeta;
        final TextView tvAddress;
        final TextView tvOwner;
        final MaterialButton btnEdit;
        final MaterialButton btnChargers;
        final MaterialButton btnDelete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvAdminStationName);
            tvStatus = itemView.findViewById(R.id.tvAdminStationStatus);
            tvMeta = itemView.findViewById(R.id.tvAdminStationMeta);
            tvAddress = itemView.findViewById(R.id.tvAdminStationAddress);
            tvOwner = itemView.findViewById(R.id.tvAdminStationOwner);
            btnEdit = itemView.findViewById(R.id.btnEditAdminStation);
            btnChargers = itemView.findViewById(R.id.btnStationChargers);
            btnDelete = itemView.findViewById(R.id.btnDeleteAdminStation);
        }
    }
}
