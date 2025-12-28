package com.example.bc;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.IBinder;
import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;
import java.util.ArrayList;
import java.util.List;
import java.util.Random; // Import thư viện Random

public class MusicService extends Service {

    public static final String ACTION_META = "com.example.bc.ACTION_META";
    private static final String CHANNEL_ID = "MusicChannel";

    public interface OnSongChangedListener {
        void onSongUpdate(Song newSong);
        void onPlayerStateChanged(boolean isPlaying);
    }

    // Danh sách các listener (để cả MiniPlayer và FullPlayer cùng nghe)
    private List<OnSongChangedListener> listeners = new ArrayList<>();

    public void addListener(OnSongChangedListener listener) {
        if (!listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(OnSongChangedListener listener) {
        listeners.remove(listener);
    }

    private final IBinder binder = new LocalBinder();
    private MediaPlayer mediaPlayer;
    private ArrayList<Song> playlist = new ArrayList<>();
    private int currentIndex = -1;

    // --- BIẾN CHO TÍNH NĂNG SHUFFLE ---
    private boolean isShuffle = false;

    public class LocalBinder extends Binder {
        public MusicService getService() { return MusicService.this; }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) { return binder; }

    public void setPlaylist(ArrayList<Song> list) {
        if (list != null) this.playlist = list;
    }

    // --- CÁC HÀM QUẢN LÝ SHUFFLE ---
    public boolean toggleShuffle() {
        isShuffle = !isShuffle;
        return isShuffle;
    }

    public boolean isShuffleMode() {
        return isShuffle;
    }
    // --------------------------------

    public void playIndex(int index) {
        if (playlist == null || playlist.isEmpty()) return;
        if (index < 0) index = 0;
        if (index >= playlist.size()) index = 0;

        currentIndex = index;
        notifyUI();
        startPlayerForCurrent();
    }

    // --- HÀM NEXT ĐÃ SỬA ---
    public void next() {
        if (playlist == null || playlist.isEmpty()) return;

        if (isShuffle) {
            // LOGIC NGẪU NHIÊN
            if (playlist.size() > 1) {
                int newIndex = currentIndex;
                Random random = new Random();
                // Random cho đến khi ra số khác bài hiện tại
                while (newIndex == currentIndex) {
                    newIndex = random.nextInt(playlist.size());
                }
                currentIndex = newIndex;
            }
        } else {
            // LOGIC TUẦN TỰ BÌNH THƯỜNG
            currentIndex = (currentIndex + 1) % playlist.size();
        }

        notifyUI();
        startPlayerForCurrent();
    }

    public void previous() {
        if (playlist == null || playlist.isEmpty()) return;
        int currentPos = getCurrentPosition();
        if (currentPos > 3000) {
            seekTo(0);
            return;
        }
        currentIndex = (currentIndex - 1 + playlist.size()) % playlist.size();
        notifyUI();
        startPlayerForCurrent();
    }

    private void notifyUI() {
        if (currentIndex >= 0 && currentIndex < playlist.size()) {
            Song s = playlist.get(currentIndex);
            for (OnSongChangedListener listener : listeners) {
                listener.onSongUpdate(s);
            }
        }
    }

    private void notifyPlayState() {
        boolean isPlaying = isPlaying();
        for (OnSongChangedListener listener : listeners) {
            listener.onPlayerStateChanged(isPlaying);
        }
    }

    private void startPlayerForCurrent() {
        stopAndRelease();
        if (currentIndex < 0 || currentIndex >= playlist.size()) return;

        Song s = playlist.get(currentIndex);
        mediaPlayer = new MediaPlayer();
        try {
            mediaPlayer.setDataSource(s.getPath());
            mediaPlayer.prepareAsync();

            mediaPlayer.setOnPreparedListener(mp -> {
                mp.start();
                showNotification(s);
                notifyPlayState();
            });

            mediaPlayer.setOnCompletionListener(mp -> next());

        } catch (Exception e) { e.printStackTrace(); }
    }

    public void play() {
        if (mediaPlayer != null && !mediaPlayer.isPlaying()) {
            mediaPlayer.start();
            showNotification(getCurrentSong());
            notifyPlayState();
        } else if (mediaPlayer == null && currentIndex >= 0) {
            startPlayerForCurrent();
        }
    }

    public void pause() {
        if (mediaPlayer != null && mediaPlayer.isPlaying()) {
            mediaPlayer.pause();
            showNotification(getCurrentSong());
            notifyPlayState();
        }
    }

    public boolean isPlaying() {
        try { return mediaPlayer != null && mediaPlayer.isPlaying(); } catch (Exception e) { return false; }
    }

    public int getCurrentPosition() {
        try { if (mediaPlayer != null) return mediaPlayer.getCurrentPosition(); } catch (Exception ignored) {}
        return 0;
    }

    public int getDuration() {
        try { if (mediaPlayer != null) return mediaPlayer.getDuration(); } catch (Exception ignored) {}
        return 0;
    }

    public void seekTo(int pos) {
        try { if (mediaPlayer != null) mediaPlayer.seekTo(pos); } catch (Exception ignored) {}
    }

    public Song getCurrentSong() {
        if (currentIndex >= 0 && playlist != null && currentIndex < playlist.size()) return playlist.get(currentIndex);
        return null;
    }

    private void stopAndRelease() {
        if (mediaPlayer != null) {
            try { if (mediaPlayer.isPlaying()) mediaPlayer.stop(); } catch (Exception ignored) {}
            try { mediaPlayer.release(); } catch (Exception ignored) {}
            mediaPlayer = null;
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel serviceChannel = new NotificationChannel(
                    CHANNEL_ID, "Music Player Channel", NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) manager.createNotificationChannel(serviceChannel);
        }
    }

    private void showNotification(Song song) {
        if (song == null) return;
        try {
            Intent notificationIntent = new Intent(this, MainActivity.class);
            PendingIntent pendingIntent = PendingIntent.getActivity(this, 0, notificationIntent, PendingIntent.FLAG_IMMUTABLE);

            int icon = isPlaying() ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play;
            String btnTitle = isPlaying() ? "Pause" : "Play";

            Notification notification = new NotificationCompat.Builder(this, CHANNEL_ID)
                    .setContentTitle(song.getTitle())
                    .setContentText(song.getArtist())
                    .setSmallIcon(android.R.drawable.ic_media_play)
                    .setContentIntent(pendingIntent)
                    .setOngoing(isPlaying())
                    .addAction(icon, btnTitle, null)
                    .setPriority(NotificationCompat.PRIORITY_LOW)
                    .build();
            startForeground(1, notification);
        } catch (Exception e) { e.printStackTrace(); }
    }

    @Override
    public void onDestroy() { stopAndRelease(); super.onDestroy(); }
}