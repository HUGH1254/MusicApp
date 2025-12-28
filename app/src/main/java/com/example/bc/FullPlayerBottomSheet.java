package com.example.bc;

import android.graphics.Color;
import android.graphics.Typeface;
import android.media.MediaMetadataRetriever;
import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FullPlayerBottomSheet extends BottomSheetDialogFragment implements MusicService.OnSongChangedListener {

    // --- 1. CLASS LƯU TRỮ LỜI BÀI HÁT (Inner Class) ---
    public static class LrcLine {
        public long time;   // Thời gian bắt đầu (mili giây)
        public String text; // Nội dung câu hát

        public LrcLine(long time, String text) {
            this.time = time;
            this.text = text;
        }
    }
    // --------------------------------------------------

    private TextView tvTitleFull, tvArtistFull, tvTimeCur, tvTimeDur;
    private SeekBar seekBarFull;
    private ImageButton btnPlayFull, btnNextFull, btnPrevFull;
    private ImageButton btnShuffle, btnLyrics; // Nút Lyrics

    private ImageView imgCoverLarge;
    private ScrollView scrollLyrics;
    private TextView tvLyrics;

    private boolean isLyricsShowing = false;
    private boolean isLrcMode = false; // Cờ kiểm tra xem đang dùng file .lrc hay .txt
    private List<LrcLine> lrcList = new ArrayList<>(); // Danh sách chứa lời Karaoke

    private MusicService service;
    private Handler handler = new Handler();

    public void setService(MusicService s) {
        this.service = s;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_full_player, container, false);

        // Ánh xạ View
        tvTitleFull = v.findViewById(R.id.tvTitleFull);
        tvArtistFull = v.findViewById(R.id.tvArtistFull);
        seekBarFull = v.findViewById(R.id.seekBarFull);
        btnPlayFull = v.findViewById(R.id.btnPlayFull);
        btnNextFull = v.findViewById(R.id.btnNextFull);
        btnPrevFull = v.findViewById(R.id.btnPrevFull);
        tvTimeCur = v.findViewById(R.id.tvTimeCur);
        tvTimeDur = v.findViewById(R.id.tvTimeDur);

        btnShuffle = v.findViewById(R.id.btnShuffle);
        btnLyrics = v.findViewById(R.id.btnLyrics); // Nút Lyrics

        imgCoverLarge = v.findViewById(R.id.imgCoverLarge);
        scrollLyrics = v.findViewById(R.id.scrollLyrics);
        tvLyrics = v.findViewById(R.id.tvLyrics);

        // Sự kiện các nút
        btnPlayFull.setOnClickListener(view -> {
            if (service != null) {
                if (service.isPlaying()) service.pause(); else service.play();
            }
        });

        btnNextFull.setOnClickListener(view -> { if (service != null) service.next(); });
        btnPrevFull.setOnClickListener(view -> { if (service != null) service.previous(); });

        btnShuffle.setOnClickListener(view -> {
            if (service != null) updateShuffleButton(service.toggleShuffle());
        });

        // Sự kiện Bật/Tắt Lời bài hát
        btnLyrics.setOnClickListener(view -> toggleLyrics(!isLyricsShowing));

        // Sự kiện thanh tua
        seekBarFull.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {}
            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (service != null) service.seekTo(seekBar.getProgress());
            }
        });

        return v;
    }

    // --- LOGIC GIAO DIỆN ---
    private void updateShuffleButton(boolean isShuffle) {
        if (isShuffle) btnShuffle.setColorFilter(Color.parseColor("#FF9800")); // Cam
        else btnShuffle.setColorFilter(Color.parseColor("#888888")); // Xám
    }

    private void toggleLyrics(boolean show) {
        isLyricsShowing = show;
        if (show) {
            imgCoverLarge.setVisibility(View.GONE);
            scrollLyrics.setVisibility(View.VISIBLE);
            btnLyrics.setColorFilter(Color.parseColor("#FF9800")); // Sáng đèn nút Lyrics

            // Tải lời nếu chưa có
            if (service != null) loadLyrics(service.getCurrentSong());
        } else {
            imgCoverLarge.setVisibility(View.VISIBLE);
            scrollLyrics.setVisibility(View.GONE);
            btnLyrics.setColorFilter(Color.parseColor("#888888")); // Tắt đèn
        }
    }

    // --- LOGIC ĐỌC FILE LỜI BÀI HÁT (QUAN TRỌNG) ---
    private void loadLyrics(Song song) {
        if (song == null) return;

        lrcList.clear(); // Xóa lời cũ
        isLrcMode = false;
        tvLyrics.setText("Đang tìm lời bài hát...");
        tvLyrics.setTextSize(16); // Reset kích thước chữ
        tvLyrics.setTypeface(null, Typeface.NORMAL);

        String path = song.getPath(); // Đường dẫn file nhạc

        // 1. Ưu tiên tìm file .lrc (Karaoke)
        File fileLrc = new File(path.replace(".mp3", ".lrc"));
        if (fileLrc.exists()) {
            parseLrcFile(fileLrc);
            return; // Nếu có file .lrc thì dừng, không tìm .txt nữa
        }

        // 2. Nếu không có .lrc -> Tìm file .txt (Lời tĩnh)
        File fileTxt = new File(path.replace(".mp3", ".txt"));
        if (fileTxt.exists()) {
            readTxtFile(fileTxt);
            return;
        }

        // 3. Không tìm thấy gì
        tvLyrics.setText("Bài hát: " + song.getTitle() + "\n(Chưa tìm thấy file .lrc hoặc .txt)");
    }

    // Hàm đọc file .lrc và tách thời gian
    private void parseLrcFile(File file) {
        try {
            BufferedReader br = new BufferedReader(new FileReader(file));
            String line;
            // Regex để bắt định dạng [00:12.50]
            Pattern p = Pattern.compile("\\[(\\d{2}):(\\d{2})\\.(\\d{2,3})\\](.*)");

            while ((line = br.readLine()) != null) {
                Matcher m = p.matcher(line);
                if (m.find()) {
                    long min = Long.parseLong(m.group(1));
                    long sec = Long.parseLong(m.group(2));
                    long ms = Long.parseLong(m.group(3));
                    if (m.group(3).length() == 2) ms *= 10; // Chuẩn hóa mili giây

                    long time = (min * 60 * 1000) + (sec * 1000) + ms;
                    String text = m.group(4).trim();
                    lrcList.add(new LrcLine(time, text));
                }
            }
            br.close();

            if (!lrcList.isEmpty()) {
                isLrcMode = true; // Bật chế độ Karaoke
                tvLyrics.setText("Sẵn sàng phát lời bài hát...");
                tvLyrics.setTextSize(22); // Chữ to hơn cho dễ đọc
                tvLyrics.setTypeface(null, Typeface.BOLD);
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    // Hàm đọc file .txt thường
    private void readTxtFile(File file) {
        try {
            StringBuilder text = new StringBuilder();
            BufferedReader br = new BufferedReader(new FileReader(file));
            String line;
            while ((line = br.readLine()) != null) text.append(line).append("\n");
            br.close();
            tvLyrics.setText(text.toString());
        } catch (Exception e) { e.printStackTrace(); }
    }

    // --- VÒNG ĐỜI & SỰ KIỆN ---

    @Override
    public void onResume() {
        super.onResume();
        if (service != null) {
            service.addListener(this);
            onSongUpdate(service.getCurrentSong());
            onPlayerStateChanged(service.isPlaying());
            updateShuffleButton(service.isShuffleMode());
        }
        handler.post(updateRunnable);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (service != null) service.removeListener(this);
        handler.removeCallbacks(updateRunnable);
    }

    @Override
    public void onSongUpdate(Song newSong) {
        if (newSong == null) return;
        if (getActivity() != null && isAdded()) {
            getActivity().runOnUiThread(() -> {
                tvTitleFull.setText(newSong.getTitle());
                tvArtistFull.setText(newSong.getArtist());

                // Tải lại lời nếu đang mở màn hình lời
                if (isLyricsShowing) loadLyrics(newSong);

                // Load ảnh bìa (Dùng MediaMetadataRetriever + Glide)
                loadCoverArt(newSong);

                // Cập nhật tổng thời gian
                tvTimeDur.postDelayed(() -> {
                    if (service != null) {
                        int dur = service.getDuration();
                        if (dur > 0) {
                            seekBarFull.setMax(dur);
                            tvTimeDur.setText(formatMs(dur));
                        }
                    }
                }, 300);
            });
        }
    }

    // Tách hàm load ảnh ra cho gọn
    private void loadCoverArt(Song song) {
        byte[] art = null;
        try {
            MediaMetadataRetriever mmr = new MediaMetadataRetriever();
            mmr.setDataSource(song.getPath());
            art = mmr.getEmbeddedPicture();
            mmr.release();
        } catch (Exception e) {}

        if (art != null) {
            Glide.with(this).load(art).placeholder(android.R.drawable.ic_media_play).centerCrop().into(imgCoverLarge);
        } else {
            imgCoverLarge.setImageResource(android.R.drawable.ic_media_play);
        }
    }

    @Override
    public void onPlayerStateChanged(boolean isPlaying) {
        if (getActivity() != null) {
            getActivity().runOnUiThread(() ->
                    btnPlayFull.setImageResource(isPlaying ? R.drawable.ic_pause : R.drawable.ic_play)
            );
        }
    }

    // --- RUNNABLE: CẬP NHẬT SEEKBAR & KARAOKE ---
    private final Runnable updateRunnable = new Runnable() {
        @Override
        public void run() {
            if (service != null) {
                int currentPos = service.getCurrentPosition();
                seekBarFull.setProgress(currentPos);
                tvTimeCur.setText(formatMs(currentPos));

                // LOGIC CHẠY CHỮ KARAOKE
                if (isLyricsShowing && isLrcMode && !lrcList.isEmpty()) {
                    syncLyrics(currentPos);
                }
            }
            handler.postDelayed(this, 200); // Cập nhật nhanh hơn (200ms) để chữ khớp nhạc
        }
    };

    // Hàm đồng bộ chữ
    private void syncLyrics(int currentPos) {
        String currentLine = "";
        for (int i = 0; i < lrcList.size(); i++) {
            LrcLine line = lrcList.get(i);
            // Nếu thời gian của dòng này đã qua -> Có thể là dòng đang hát
            if (line.time <= currentPos + 200) { // +200ms để chữ hiện sớm hơn xíu cho dễ đọc
                currentLine = line.text;
            } else {
                break; // Gặp dòng tương lai thì dừng
            }
        }
        // Chỉ cập nhật nếu dòng chữ thay đổi để tránh lag
        if (!currentLine.isEmpty() && !tvLyrics.getText().equals(currentLine)) {
            tvLyrics.setText(currentLine);
        }
    }

    private String formatMs(int ms) {
        if (ms < 0) ms = 0;
        int s = (ms / 1000) % 60;
        int m = (ms / (1000 * 60)) % 60;
        return String.format("%02d:%02d", m, s);
    }
}