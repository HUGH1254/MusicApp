package com.example.bc;

import android.Manifest;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.ContentUris;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.IBinder;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SearchView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends AppCompatActivity implements MusicService.OnSongChangedListener {

    private static final int PERMISSION_REQ_CODE = 101;
    private static final int REQ_CODE_DELETE = 201;
    // Không cần REQ_CODE_RENAME nữa vì ta dùng File API trực tiếp

    private RecyclerView rvSongs;
    private SongAdapter adapter;
    private ArrayList<Song> songList;
    private SearchView searchView;
    private TextView tvMiniTitle, tvMiniArtist;
    private ImageButton btnMiniPlay, btnMiniNext, btnMiniPrev;
    private View layoutMini;

    private MusicService musicService;
    private boolean bound = false;

    private Song pendingSong; // Dùng cho chức năng Xóa

    private final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            MusicService.LocalBinder lb = (MusicService.LocalBinder) binder;
            musicService = lb.getService();
            bound = true;
            musicService.addListener(MainActivity.this);

            Song current = musicService.getCurrentSong();
            if (current != null) onSongUpdate(current);
            onPlayerStateChanged(musicService.isPlaying());
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            bound = false;
            musicService = null;
        }
    };

    @Override
    public void onSongUpdate(Song newSong) {
        runOnUiThread(() -> {
            if (newSong != null) {
                if (tvMiniTitle != null) tvMiniTitle.setText(newSong.getTitle());
                if (tvMiniArtist != null) tvMiniArtist.setText(newSong.getArtist());
            }
        });
    }

    @Override
    public void onPlayerStateChanged(boolean isPlaying) {
        runOnUiThread(() -> {
            if (btnMiniPlay != null) {
                btnMiniPlay.setImageResource(isPlaying ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play);
            }
        });
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        rvSongs = findViewById(R.id.rvSongs);
        searchView = findViewById(R.id.searchView);
        tvMiniTitle = findViewById(R.id.tvMiniTitle);
        tvMiniArtist = findViewById(R.id.tvMiniArtist);
        btnMiniPlay = findViewById(R.id.btnMiniPlay);
        btnMiniNext = findViewById(R.id.btnMiniNext);
        btnMiniPrev = findViewById(R.id.btnMiniPrev);
        layoutMini = findViewById(R.id.layoutMiniPlayer);

        songList = new ArrayList<>();

        adapter = new SongAdapter(this, songList, position -> {
            Intent svc = new Intent(this, MusicService.class);
            startService(svc);
            bindService(svc, conn, BIND_AUTO_CREATE);
            ArrayList<Song> currentList = adapter.getDisplayList();

            if (bound && musicService != null) {
                musicService.setPlaylist(currentList);
                musicService.playIndex(position);
            } else {
                layoutMini.postDelayed(() -> {
                    if (bound && musicService != null) {
                        musicService.setPlaylist(currentList);
                        musicService.playIndex(position);
                    }
                }, 300);
            }
        }, new SongAdapter.OnMenuListener() {
            @Override
            public void onRename(int position) {
                showRenameDialog(position);
            }
            @Override
            public void onDelete(int position) {
                showDeleteDialog(position);
            }
        });

        rvSongs.setLayoutManager(new LinearLayoutManager(this));
        rvSongs.setAdapter(adapter);

        checkPermissions();

        if (searchView != null) {
            searchView.clearFocus();
            searchView.setOnQueryTextListener(new SearchView.OnQueryTextListener() {
                @Override public boolean onQueryTextSubmit(String query) { return false; }
                @Override public boolean onQueryTextChange(String newText) {
                    filterList(newText);
                    return true;
                }
            });
        }

        btnMiniPlay.setOnClickListener(v -> {
            if (bound && musicService != null) {
                if (musicService.isPlaying()) musicService.pause(); else musicService.play();
            }
        });
        btnMiniNext.setOnClickListener(v -> { if (bound && musicService != null) musicService.next(); });
        btnMiniPrev.setOnClickListener(v -> { if (bound && musicService != null) musicService.previous(); });

        layoutMini.setOnClickListener(v -> {
            FullPlayerBottomSheet sheet = new FullPlayerBottomSheet();
            if (bound && musicService != null) sheet.setService(musicService);
            sheet.show(getSupportFragmentManager(), "full_player");
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (bound && musicService != null) {
            musicService.removeListener(this);
            unbindService(conn);
            bound = false;
        }
    }

    private void checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                try {
                    Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                    intent.addCategory("android.intent.category.DEFAULT");
                    intent.setData(Uri.parse(String.format("package:%s", getApplicationContext().getPackageName())));
                    startActivityForResult(intent, PERMISSION_REQ_CODE);
                } catch (Exception e) {
                    Intent intent = new Intent();
                    intent.setAction(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION);
                    startActivityForResult(intent, PERMISSION_REQ_CODE);
                }
                Toast.makeText(this, "Hãy cấp quyền 'Truy cập tất cả tệp' để đọc lời bài hát và đổi tên!", Toast.LENGTH_LONG).show();
            } else {
                loadSongs();
            }
        } else {
            String permission = Manifest.permission.READ_EXTERNAL_STORAGE;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                permission = Manifest.permission.READ_MEDIA_AUDIO;
            }
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, new String[]{permission}, PERMISSION_REQ_CODE);
            } else {
                loadSongs();
            }
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQ_CODE && grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            loadSongs();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, @Nullable Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        if (requestCode == PERMISSION_REQ_CODE) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                if (Environment.isExternalStorageManager()) {
                    loadSongs();
                    Toast.makeText(this, "Đã cấp quyền!", Toast.LENGTH_SHORT).show();
                }
            }
        }

        if (resultCode == RESULT_OK && requestCode == REQ_CODE_DELETE) {
            Toast.makeText(this, "Xóa thành công!", Toast.LENGTH_SHORT).show();
            if (musicService != null && pendingSong != null && musicService.getCurrentSong() != null) {
                if (musicService.getCurrentSong().getPath().equals(pendingSong.getPath())) {
                    musicService.next();
                }
            }
            loadSongs(); // Xóa xong thì load lại list
        }
    }

    // --- CÁC HÀM XỬ LÝ ĐỔI TÊN & XÓA ---

    private Uri getUriFromPath(String path) {
        Uri contentUri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        try (Cursor cursor = getContentResolver().query(contentUri,
                new String[]{MediaStore.Audio.Media._ID},
                MediaStore.Audio.Media.DATA + "=?",
                new String[]{path}, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                long id = cursor.getLong(0);
                return ContentUris.withAppendedId(contentUri, id);
            }
        } catch (Exception ignored) {}
        return null;
    }

    private void showDeleteDialog(int position) {
        Song song = adapter.getDisplayList().get(position);
        Uri uri = getUriFromPath(song.getPath());

        if (uri == null) {
            // Fallback xóa file thường
            File f = new File(song.getPath());
            if (f.delete()) {
                Toast.makeText(this, "Đã xóa file!", Toast.LENGTH_SHORT).show();
                loadSongs();
            } else {
                Toast.makeText(this, "Lỗi xóa file!", Toast.LENGTH_SHORT).show();
            }
            return;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                List<Uri> uris = new ArrayList<>();
                uris.add(uri);
                PendingIntent pi = MediaStore.createDeleteRequest(getContentResolver(), uris);
                pendingSong = song;
                startIntentSenderForResult(pi.getIntentSender(), REQ_CODE_DELETE, null, 0, 0, 0, null);
            } catch (Exception e) {
                Toast.makeText(this, "Lỗi: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showRenameDialog(int position) {
        Song song = adapter.getDisplayList().get(position);
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("Đổi tên bài hát");
        final EditText input = new EditText(this);

        File f = new File(song.getPath());
        String nameToShow = f.getName();
        if (nameToShow.toLowerCase().endsWith(".mp3")) {
            nameToShow = nameToShow.substring(0, nameToShow.length() - 4);
        }

        input.setText(nameToShow);
        builder.setView(input);

        builder.setPositiveButton("Lưu", (dialog, which) -> {
            String newName = input.getText().toString().trim();
            if (!newName.isEmpty()) {
                // Gọi hàm đổi tên mới
                performRename(song, newName);
            }
        });
        builder.setNegativeButton("Hủy", (d, w) -> d.cancel());
        builder.show();
    }

    // --- HÀM ĐỔI TÊN ĐÃ ĐƯỢC VIẾT LẠI (SỬA LỖI LIST & LỜI) ---
    private void performRename(Song oldSong, String newNameWithoutExt) {
        // 1. Chuẩn bị đường dẫn cũ và mới
        File oldFile = new File(oldSong.getPath());
        String parent = oldFile.getParent();
        String newName = newNameWithoutExt + ".mp3";
        File newFile = new File(parent, newName);

        if (newFile.exists()) {
            Toast.makeText(this, "Tên file đã tồn tại!", Toast.LENGTH_SHORT).show();
            return;
        }

        // 2. Thực hiện đổi tên file MP3 (Dùng File API vì đã có quyền ALL FILES)
        boolean success = oldFile.renameTo(newFile);

        if (success) {
            // 3. --- QUAN TRỌNG: TÌM VÀ ĐỔI TÊN LUÔN FILE LỜI (.LRC / .TXT) ---
            renameLyricsFiles(oldFile.getAbsolutePath(), newFile.getAbsolutePath());

            // 4. Báo cho hệ thống Android biết file cũ mất, file mới xuất hiện
            MediaScannerConnection.scanFile(this, new String[]{oldFile.getAbsolutePath()}, null, null); // Quét cái cũ để xóa cache
            MediaScannerConnection.scanFile(this, new String[]{newFile.getAbsolutePath()}, null, null); // Quét cái mới để thêm vào cache

            // 5. --- QUAN TRỌNG: CẬP NHẬT GIAO DIỆN NGAY LẬP TỨC ---
            updateListUI(oldSong, newFile.getAbsolutePath(), newNameWithoutExt);

            Toast.makeText(this, "Đổi tên thành công!", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Đổi tên thất bại! Có thể do lỗi hệ thống.", Toast.LENGTH_SHORT).show();
        }
    }

    // Hàm phụ: Đổi tên các file lời đi kèm
    private void renameLyricsFiles(String oldMp3Path, String newMp3Path) {
        // Đổi tên file .lrc
        File oldLrc = new File(oldMp3Path.replace(".mp3", ".lrc"));
        if (oldLrc.exists()) {
            File newLrc = new File(newMp3Path.replace(".mp3", ".lrc"));
            oldLrc.renameTo(newLrc);
        }

        // Đổi tên file .txt
        File oldTxt = new File(oldMp3Path.replace(".mp3", ".txt"));
        if (oldTxt.exists()) {
            File newTxt = new File(newMp3Path.replace(".mp3", ".txt"));
            oldTxt.renameTo(newTxt);
        }
    }

    // Hàm phụ: Cập nhật List trên giao diện mà không cần reload lại từ đầu
    private void updateListUI(Song oldSong, String newPath, String newTitle) {
        // Tìm vị trí bài hát cũ trong danh sách gốc
        int index = songList.indexOf(oldSong);
        if (index != -1) {
            // Tạo một object Song mới với thông tin mới
            // Giữ nguyên tên ca sĩ cũ, chỉ đổi đường dẫn và tên bài
            Song newSong = new Song(newPath, newTitle, oldSong.getArtist());

            // Thay thế bài cũ bằng bài mới
            songList.set(index, newSong);

            // Báo cho Adapter cập nhật lại đúng dòng đó (Hiệu ứng nháy nhẹ)
            adapter.notifyItemChanged(index);

            // Cập nhật cả danh sách đang hiển thị (nếu đang search)
            adapter.setFilteredList(new ArrayList<>(songList));
        }
    }

    private void filterList(String text) {
        ArrayList<Song> filteredList = new ArrayList<>();
        if (text == null || text.isEmpty()) filteredList.addAll(songList);
        else {
            for (Song song : songList) {
                if (song.getTitle().toLowerCase().contains(text.toLowerCase()) ||
                        song.getArtist().toLowerCase().contains(text.toLowerCase())) {
                    filteredList.add(song);
                }
            }
        }
        adapter.setFilteredList(filteredList);
    }

    private void loadSongs() {
        File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MUSIC);
        songList.clear();
        ArrayList<String> pathsToScan = new ArrayList<>();

        if (dir.exists() && dir.isDirectory()) {
            File[] files = dir.listFiles();
            if (files != null) {
                for (File f : files) {
                    if (f.isFile() && f.getName().toLowerCase().endsWith(".mp3")) {
                        songList.add(getMeta(f));
                        pathsToScan.add(f.getAbsolutePath());
                    }
                }
            }
        }

        if (!pathsToScan.isEmpty()) {
            String[] paths = pathsToScan.toArray(new String[0]);
            MediaScannerConnection.scanFile(this, paths, null, null);
        }

        adapter.setFilteredList(new ArrayList<>(songList));
        if (songList.isEmpty()) Toast.makeText(this, "Không tìm thấy nhạc!", Toast.LENGTH_LONG).show();
    }

    private Song getMeta(File file) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        String title = file.getName();
        String artist = "<Không rõ>";
        try {
            mmr.setDataSource(file.getAbsolutePath());
            String t = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            String a = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            if (t != null) title = t;
            if (a != null) artist = a;
        } catch (Exception ignored) {}
        return new Song(file.getAbsolutePath(), title, artist);
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (!bound) {
            Intent svc = new Intent(this, MusicService.class);
            bindService(svc, conn, BIND_AUTO_CREATE);
        }
    }
}