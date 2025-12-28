package com.example.bc;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.PopupMenu;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.ArrayList;
import java.util.List;

public class SongAdapter extends RecyclerView.Adapter<SongAdapter.VH> {

    public interface OnItemClick {
        void onClick(int position);
    }

    // Interface để gửi lệnh về MainActivity
    public interface OnMenuListener {
        void onRename(int position);
        void onDelete(int position);
    }

    private List<Song> displayList;
    private OnItemClick listener;
    private OnMenuListener menuListener;
    private Context ctx;

    public SongAdapter(Context ctx, List<Song> songs, OnItemClick listener, OnMenuListener menuListener) {
        this.ctx = ctx;
        this.displayList = new ArrayList<>(songs);
        this.listener = listener;
        this.menuListener = menuListener;
    }

    public void setFilteredList(List<Song> filteredList) {
        this.displayList = filteredList;
        notifyDataSetChanged();
    }

    public ArrayList<Song> getDisplayList() {
        return (ArrayList<Song>) displayList;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_song, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH holder, int position) {
        Song s = displayList.get(position);
        holder.tvTitle.setText(s.getTitle());
        holder.tvArtist.setText(s.getArtist());

        holder.itemView.setOnClickListener(v -> {
            int currentPos = holder.getAdapterPosition();
            if (currentPos != RecyclerView.NO_POSITION && listener != null) {
                listener.onClick(currentPos);
            }
        });

        holder.btnMenu.setOnClickListener(v -> {
            PopupMenu popup = new PopupMenu(ctx, holder.btnMenu);
            popup.getMenu().add(0, 1, 0, "Đổi tên");
            popup.getMenu().add(0, 2, 0, "Xóa");

            popup.setOnMenuItemClickListener(item -> {
                int currentPos = holder.getAdapterPosition();
                if (currentPos == RecyclerView.NO_POSITION) return false;

                switch (item.getItemId()) {
                    case 1: // Rename
                        if (menuListener != null) menuListener.onRename(currentPos);
                        return true;
                    case 2: // Delete
                        if (menuListener != null) menuListener.onDelete(currentPos);
                        return true;
                }
                return false;
            });
            popup.show();
        });
    }

    @Override
    public int getItemCount() {
        return (displayList != null) ? displayList.size() : 0;
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView tvTitle, tvArtist;
        ImageButton btnMenu;

        VH(View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvArtist = itemView.findViewById(R.id.tvArtist);
            btnMenu = itemView.findViewById(R.id.btnMenu);
        }
    }
}