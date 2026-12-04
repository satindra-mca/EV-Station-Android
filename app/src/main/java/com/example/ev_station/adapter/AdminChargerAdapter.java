package com.example.ev_station.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.ev_station.R;
import com.example.ev_station.model.response.ChargerResponse;
import com.google.android.material.button.MaterialButton;

import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Displays chargers for a selected station in Admin Charger Management
 * with Edit, Connectors shortcut and Delete actions.
 */
public class AdminChargerAdapter
        extends RecyclerView.Adapter<AdminChargerAdapter.ViewHolder> {

    public interface OnChargerActionListener {
        void onEditCharger(ChargerResponse charger);
        void onManageConnectors(ChargerResponse charger);
        void onDeleteCharger(ChargerResponse charger);
    }

    private final List<ChargerResponse> chargers = new ArrayList<>();
    private OnChargerActionListener actionListener;
    private boolean actionsEnabled = true;

    public void setOnChargerActionListener(OnChargerActionListener listener) {
        this.actionListener = listener;
    }

    public void setActionsEnabled(boolean enabled) {
        this.actionsEnabled = enabled;
        notifyDataSetChanged();
    }

    public void setChargers(List<ChargerResponse> newChargers) {
        chargers.clear();
        if (newChargers != null) {
            for (ChargerResponse charger : newChargers) {
                if (charger != null) {
                    chargers.add(charger);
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
                .inflate(R.layout.item_admin_charger, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ViewHolder holder,
            int position
    ) {
        ChargerResponse charger = chargers.get(position);
        Context context = holder.itemView.getContext();
        String unknown = context.getString(R.string.station_details_unknown);

        holder.tvType.setText(safeText(charger.getChargerType(), unknown));

        if (charger.getPricePerKwh() != null) {
            holder.tvPrice.setText(context.getString(
                    R.string.charger_price_format,
                    charger.getPricePerKwh()
                            .setScale(2, RoundingMode.HALF_UP)
                            .toPlainString()
            ));
        } else {
            holder.tvPrice.setText(R.string.charger_price_unavailable);
        }

        int count = charger.getNoOfConnector() != null
                ? charger.getNoOfConnector()
                : 0;
        holder.tvDetails.setText(
                context.getString(
                        R.string.charger_power_format,
                        safeText(charger.getChargerRating(), unknown)
                )
                        + " • "
                        + context.getString(
                                R.string.charger_connector_rating_format,
                                safeText(charger.getConnectorRating(), unknown)
                        )
                        + " • "
                        + context.getString(
                                R.string.charger_connector_count_format,
                                count
                        )
        );

        boolean valid = charger.getId() != null && charger.getId() > 0;
        holder.btnEdit.setEnabled(actionsEnabled && valid);
        holder.btnConnectors.setEnabled(actionsEnabled && valid);
        holder.btnDelete.setEnabled(actionsEnabled && valid);

        holder.btnEdit.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onEditCharger(chargers.get(pos));
            }
        });
        holder.btnConnectors.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onManageConnectors(chargers.get(pos));
            }
        });
        holder.btnDelete.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onDeleteCharger(chargers.get(pos));
            }
        });
    }

    private String safeText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    @Override
    public int getItemCount() {
        return chargers.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {

        final TextView tvType;
        final TextView tvPrice;
        final TextView tvDetails;
        final MaterialButton btnEdit;
        final MaterialButton btnConnectors;
        final MaterialButton btnDelete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvType = itemView.findViewById(R.id.tvAdminChargerType);
            tvPrice = itemView.findViewById(R.id.tvAdminChargerPrice);
            tvDetails = itemView.findViewById(R.id.tvAdminChargerDetails);
            btnEdit = itemView.findViewById(R.id.btnEditAdminCharger);
            btnConnectors = itemView.findViewById(R.id.btnAdminChargerConnectors);
            btnDelete = itemView.findViewById(R.id.btnDeleteAdminCharger);
        }
    }
}
