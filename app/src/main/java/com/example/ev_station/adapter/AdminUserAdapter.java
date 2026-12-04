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
import com.example.ev_station.model.response.UserResponse;
import com.google.android.material.button.MaterialButton;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Displays user accounts in Admin User Management with safe delete actions.
 */
public class AdminUserAdapter
        extends RecyclerView.Adapter<AdminUserAdapter.ViewHolder> {

    public interface OnDeleteUserListener {
        void onDeleteUser(UserResponse user);
    }

    private final List<UserResponse> users = new ArrayList<>();
    private OnDeleteUserListener deleteListener;
    private boolean actionsEnabled = true;

    public void setOnDeleteUserListener(OnDeleteUserListener listener) {
        this.deleteListener = listener;
    }

    public void setActionsEnabled(boolean enabled) {
        this.actionsEnabled = enabled;
        notifyDataSetChanged();
    }

    public void setUsers(List<UserResponse> newUsers) {
        users.clear();
        if (newUsers != null) {
            for (UserResponse user : newUsers) {
                if (user != null) {
                    users.add(user);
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
                .inflate(R.layout.item_admin_user, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(
            @NonNull ViewHolder holder,
            int position
    ) {
        UserResponse user = users.get(position);
        Context context = holder.itemView.getContext();

        holder.tvName.setText(safeText(user.getName(), context));
        holder.tvEmail.setText(safeText(user.getEmail(), context));

        long id = user.getId() != null ? user.getId() : 0L;
        String mobile = safeText(user.getMobile(), context);
        holder.tvMeta.setText(
                context.getString(R.string.admin_user_id_role, id, mobile)
        );

        String role = user.getRole() == null
                ? ""
                : user.getRole().trim().toUpperCase(Locale.ROOT);
        holder.tvRole.setText(
                role.isEmpty()
                        ? context.getString(R.string.station_details_unknown)
                        : role
        );

        boolean isAdmin = "ADMIN".equals(role);
        int roleColor = isAdmin
                ? R.color.ev_warning
                : "OWNER".equals(role)
                ? R.color.ev_secondary
                : R.color.ev_primary;
        holder.tvRole.setTextColor(ContextCompat.getColor(context, roleColor));

        if (isAdmin) {
            holder.btnDelete.setEnabled(false);
            holder.btnDelete.setText(R.string.admin_user_protected);
        } else {
            boolean valid = user.getId() != null && user.getId() > 0;
            holder.btnDelete.setEnabled(actionsEnabled && valid);
            holder.btnDelete.setText(R.string.admin_delete);
        }

        holder.btnDelete.setOnClickListener(v -> {
            int pos = holder.getBindingAdapterPosition();
            if (pos != RecyclerView.NO_POSITION
                    && deleteListener != null
                    && !"ADMIN".equalsIgnoreCase(users.get(pos).getRole())) {
                deleteListener.onDeleteUser(users.get(pos));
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
        return users.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {

        final TextView tvName;
        final TextView tvRole;
        final TextView tvEmail;
        final TextView tvMeta;
        final MaterialButton btnDelete;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvAdminUserName);
            tvRole = itemView.findViewById(R.id.tvAdminUserRole);
            tvEmail = itemView.findViewById(R.id.tvAdminUserEmail);
            tvMeta = itemView.findViewById(R.id.tvAdminUserMeta);
            btnDelete = itemView.findViewById(R.id.btnDeleteAdminUser);
        }
    }
}
