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
import com.example.ev_station.model.response.AdminOwnerResponse;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;

/**
 * Displays station owners with Assign and Unassign Station actions.
 */
public class AdminOwnerAdapter
        extends RecyclerView.Adapter<AdminOwnerAdapter.ViewHolder> {

    public interface OnOwnerActionListener {
        void onAssignStation(AdminOwnerResponse owner);
        void onUnassignStation(AdminOwnerResponse owner);
    }

    private final List<AdminOwnerResponse> owners = new ArrayList<>();
    private OnOwnerActionListener actionListener;
    private boolean actionsEnabled = true;

    public void setOnOwnerActionListener(OnOwnerActionListener listener) {
        this.actionListener = listener;
    }

    public void setActionsEnabled(boolean enabled) {
        this.actionsEnabled = enabled;
        notifyDataSetChanged();
    }

    public void setOwners(List<AdminOwnerResponse> newOwners) {
        owners.clear();
        if (newOwners != null) {
            for (AdminOwnerResponse owner : newOwners) {
                if (owner != null) {
                    owners.add(owner);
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
                .inflate(R.layout.item_admin_owner, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ViewHolder holder,
            int position
    ) {
        AdminOwnerResponse owner = owners.get(position);
        Context context = holder.itemView.getContext();

        holder.tvName.setText(safeText(owner.getName(), context));
        holder.tvEmail.setText(safeText(owner.getEmail(), context));

        long id = owner.getId() != null ? owner.getId() : 0L;
        String mobile = safeText(owner.getMobile(), context);
        holder.tvMobile.setText(
                context.getString(R.string.admin_user_id_role, id, mobile)
        );

        boolean hasStation = owner.getStationId() != null && owner.getStationId() > 0;
        if (hasStation) {
            String stationName = safeText(owner.getStationName(), context);
            holder.tvStation.setText(
                    context.getString(
                            R.string.admin_owner_assigned_station,
                            stationName,
                            owner.getStationId()
                    )
            );
            holder.tvStation.setTextColor(
                    ContextCompat.getColor(context, R.color.ev_success)
            );
        } else {
            holder.tvStation.setText(R.string.admin_owner_unassigned);
            holder.tvStation.setTextColor(
                    ContextCompat.getColor(context, R.color.ev_text_secondary)
            );
        }

        boolean validOwner = owner.getId() != null && owner.getId() > 0;
        holder.btnAssign.setEnabled(actionsEnabled && validOwner && !hasStation);
        holder.btnUnassign.setEnabled(actionsEnabled && validOwner && hasStation);

        holder.btnAssign.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onAssignStation(owners.get(pos));
            }
        });

        holder.btnUnassign.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION && actionListener != null) {
                actionListener.onUnassignStation(owners.get(pos));
            }
        });
    }

    private String safeText(String value, Context context) {
        if (value == null || value.trim().isEmpty()) {
            return context.getString(R.string.station_details_unknown);
        }
        return value.trim();
    }

    @Override
    public int getItemCount() {
        return owners.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {

        final TextView tvName;
        final TextView tvEmail;
        final TextView tvMobile;
        final TextView tvStation;
        final MaterialButton btnAssign;
        final MaterialButton btnUnassign;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvAdminOwnerName);
            tvEmail = itemView.findViewById(R.id.tvAdminOwnerEmail);
            tvMobile = itemView.findViewById(R.id.tvAdminOwnerMobile);
            tvStation = itemView.findViewById(R.id.tvAdminOwnerStation);
            btnAssign = itemView.findViewById(R.id.btnAssignOwnerStation);
            btnUnassign = itemView.findViewById(R.id.btnUnassignOwnerStation);
        }
    }
}
