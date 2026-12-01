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
 * Displays owner station chargers with Edit and Delete actions.
 */
public class OwnerChargerAdapter
        extends RecyclerView.Adapter<OwnerChargerAdapter.OwnerChargerViewHolder> {

    public interface OnChargerActionListener {
        void onEditCharger(ChargerResponse charger);
        void onDeleteCharger(ChargerResponse charger);
    }

    private final List<ChargerResponse> chargers = new ArrayList<>();
    private OnChargerActionListener actionListener;
    private boolean actionsEnabled = true;

    public void setOnChargerActionListener(
            OnChargerActionListener listener
    ) {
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
    public OwnerChargerViewHolder onCreateViewHolder(
            @NonNull ViewGroup parent,
            int viewType
    ) {
        View view = LayoutInflater
                .from(parent.getContext())
                .inflate(
                        R.layout.item_owner_charger,
                        parent,
                        false
                );
        return new OwnerChargerViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull OwnerChargerViewHolder holder,
            int position
    ) {
        ChargerResponse charger = chargers.get(position);
        Context context = holder.itemView.getContext();
        String unknown = context.getString(R.string.station_details_unknown);

        holder.tvChargerType.setText(
                safeText(charger.getChargerType(), unknown)
        );

        if (charger.getPricePerKwh() != null) {
            String formattedPrice = charger.getPricePerKwh()
                    .setScale(2, RoundingMode.HALF_UP)
                    .toPlainString();
            holder.tvChargerPrice.setText(
                    context.getString(R.string.charger_price_format, formattedPrice)
            );
        } else {
            holder.tvChargerPrice.setText(
                    context.getString(R.string.charger_price_unavailable)
            );
        }

        holder.tvChargerRating.setText(
                context.getString(
                        R.string.charger_power_format,
                        safeText(charger.getChargerRating(), unknown)
                )
        );

        holder.tvConnectorRating.setText(
                context.getString(
                        R.string.charger_connector_rating_format,
                        safeText(charger.getConnectorRating(), unknown)
                )
        );

        int count = charger.getNoOfConnector() != null
                ? charger.getNoOfConnector()
                : 0;
        holder.tvConnectorCount.setText(
                context.getString(R.string.charger_connector_count_format, count)
        );

        boolean valid = charger.getId() != null && charger.getId() > 0;
        holder.btnEdit.setEnabled(actionsEnabled && valid);
        holder.btnDelete.setEnabled(actionsEnabled && valid);

        holder.btnEdit.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onEditCharger(chargers.get(pos));
            }
        });

        holder.btnDelete.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onDeleteCharger(chargers.get(pos));
            }
        });
    }

    @Override
    public int getItemCount() {
        return chargers.size();
    }

    private String safeText(String value, String fallback) {
        if (value == null || value.trim().isEmpty()) {
            return fallback;
        }
        return value.trim();
    }

    static class OwnerChargerViewHolder extends RecyclerView.ViewHolder {

        final TextView tvChargerType;
        final TextView tvChargerPrice;
        final TextView tvChargerRating;
        final TextView tvConnectorRating;
        final TextView tvConnectorCount;
        final MaterialButton btnEdit;
        final MaterialButton btnDelete;

        OwnerChargerViewHolder(@NonNull View itemView) {
            super(itemView);
            tvChargerType = itemView.findViewById(R.id.tvOwnerChargerType);
            tvChargerPrice = itemView.findViewById(R.id.tvOwnerChargerPrice);
            tvChargerRating = itemView.findViewById(R.id.tvOwnerChargerRating);
            tvConnectorRating = itemView.findViewById(R.id.tvOwnerConnectorRating);
            tvConnectorCount = itemView.findViewById(R.id.tvOwnerConnectorCount);
            btnEdit = itemView.findViewById(R.id.btnEditOwnerCharger);
            btnDelete = itemView.findViewById(R.id.btnDeleteOwnerCharger);
        }
    }
}
