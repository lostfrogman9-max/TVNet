package id.ringantv.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Daftar kanal: cari, saring per grup, favorit, dan kelola sumber. */
public class MainActivity extends Activity {
    private static final int PICK_FILE = 1;
    private static final String INDONESIA_URL = "https://raw.githubusercontent.com/"
            + "lostfrogman9-max/TVNet/main/app/src/main/assets/indonesia.m3u";

    /** Satu antrean untuk semua pemuatan, supaya dua sumber tidak saling menimpa. */
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();

    private interface Fetch {
        void into(File target) throws IOException;
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable search = this::refresh;
    private final Channels channels = new Channels();

    private EditText searchBox;
    private Button groupButton, favoriteButton;
    private TextView status;
    private ListView listView;

    private String group;
    private boolean onlyFavorites;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        buildLayout();
        if (state != null) {
            group = state.getString("group");
            onlyFavorites = state.getBoolean("favorites");
        }
        if (Core.count() > 0) {
            refresh();
        } else if (playlistFile().exists()) {
            load(null, null);
        } else {
            status.setText(R.string.empty);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("group", group);
        out.putBoolean("favorites", onlyFavorites);
    }

    @Override
    protected void onDestroy() {
        main.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ---- Tampilan ----

    private void buildLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(12), dp(8), dp(12), 0);

        searchBox = new EditText(this);
        searchBox.setHint(R.string.search);
        searchBox.setSingleLine();
        searchBox.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchBox.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                main.removeCallbacks(search);
                main.postDelayed(search, 150);
            }
        });
        root.addView(searchBox, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout bar = new LinearLayout(this);
        groupButton = addButton(bar, v -> chooseGroup());
        favoriteButton = addButton(bar, v -> {
            onlyFavorites = !onlyFavorites;
            refresh();
        });
        addButton(bar, v -> chooseSource()).setText(R.string.source);
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        status = new TextView(this);
        status.setPadding(dp(4), dp(4), dp(4), dp(8));
        root.addView(status, new LinearLayout.LayoutParams(-1, -2));

        listView = new ListView(this);
        listView.setAdapter(channels);
        listView.setFastScrollEnabled(true);
        listView.setOnItemClickListener((parent, view, position, id) ->
                startActivity(new Intent(this, PlayerActivity.class)
                        .putExtra(PlayerActivity.POSITION, position)));
        listView.setOnItemLongClickListener((parent, view, position, id) -> {
            toggleFavorite(position);
            return true;
        });
        root.addView(listView, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        updateButtons();
        listView.requestFocus();
    }

    private Button addButton(LinearLayout bar, View.OnClickListener action) {
        Button button = new Button(this);
        button.setAllCaps(false);
        button.setSingleLine();
        button.setEllipsize(TextUtils.TruncateAt.END);
        button.setOnClickListener(action);
        bar.addView(button, new LinearLayout.LayoutParams(0, -2, 1));
        return button;
    }

    private void updateButtons() {
        groupButton.setText(group == null ? getString(R.string.all_groups) : group);
        favoriteButton.setText(onlyFavorites ? R.string.favorites_on : R.string.favorites_off);
    }

    private void refresh() {
        int found = Core.query(group, searchBox.getText().toString(), onlyFavorites);
        channels.show(found);
        updateButtons();
        status.setText(Core.count() == 0 ? getString(R.string.empty) : getString(R.string.found, found));
    }

    private void toggleFavorite(int position) {
        try {
            Core.toggleFavorite(position);
        } catch (IOException e) {
            toast(e.getMessage());
        }
        if (onlyFavorites) refresh();
        else channels.notifyDataSetChanged();
    }

    private void chooseGroup() {
        String[] groups = Core.groups();
        String[] labels = new String[groups.length + 1];
        labels[0] = getString(R.string.all_groups);
        System.arraycopy(groups, 0, labels, 1, groups.length);
        new AlertDialog.Builder(this)
                .setItems(labels, (dialog, which) -> {
                    group = which == 0 ? null : labels[which];
                    refresh();
                    listView.setSelection(0);
                })
                .show();
    }

    // ---- Sumber playlist ----

    private void chooseSource() {
        String[] options = getResources().getStringArray(R.array.sources);
        new AlertDialog.Builder(this)
                .setTitle(R.string.source)
                .setItems(options, (dialog, which) -> {
                    if (which == 0) loadIndonesia();
                    else if (which == 1) askUrl();
                    else if (which == 2) askXtream();
                    else if (which == 3) pickFile();
                    else if (which == 4) reload();
                    else loadSample();
                })
                .show();
    }

    private void askUrl() {
        EditText url = input(R.string.url, InputType.TYPE_TEXT_VARIATION_URI);
        form(R.string.url, () -> loadUrl(url.getText().toString().trim()), url);
    }

    private void askXtream() {
        EditText server = input(R.string.server, InputType.TYPE_TEXT_VARIATION_URI);
        EditText user = input(R.string.user, InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        EditText password = input(R.string.password, InputType.TYPE_TEXT_VARIATION_PASSWORD);
        form(R.string.xtream, () -> loadUrl(Source.xtreamUrl(
                server.getText().toString(), user.getText().toString(), password.getText().toString())),
                server, user, password);
    }

    private EditText input(int hint, int type) {
        EditText field = new EditText(this);
        field.setHint(hint);
        field.setSingleLine();
        field.setInputType(InputType.TYPE_CLASS_TEXT | type);
        return field;
    }

    private void form(int title, Runnable submit, EditText... fields) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(20), dp(8), dp(20), 0);
        for (EditText field : fields) box.addView(field, new LinearLayout.LayoutParams(-1, -2));
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(box)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.load, (dialog, which) -> submit.run())
                .show();
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("*/*");
        try {
            startActivityForResult(intent, PICK_FILE);
        } catch (ActivityNotFoundException e) {
            toast(getString(R.string.no_picker));
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != PICK_FILE || result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        android.content.ContentResolver resolver = getApplicationContext().getContentResolver();
        load(target -> {
            try (InputStream in = resolver.openInputStream(uri)) {
                if (in == null) throw new IOException("File tidak bisa dibuka");
                Source.copy(in, target);
            }
        }, "");
    }

    private void reload() {
        String url = prefs().getString("url", "");
        if (url.isEmpty()) toast(getString(R.string.no_url));
        else loadUrl(url);
    }

    private void loadUrl(String url) {
        load(target -> Source.download(url, target), url);
    }

    /** Daftar terbaru dari GitHub; kalau tidak terjangkau, pakai salinan di dalam aplikasi. */
    private void loadIndonesia() {
        android.content.res.AssetManager assets = getApplicationContext().getAssets();
        load(target -> {
            try {
                Source.download(INDONESIA_URL, target);
            } catch (IOException offline) {
                try (InputStream in = assets.open("indonesia.m3u")) {
                    Source.copy(in, target);
                }
            }
        }, INDONESIA_URL);
    }

    private void loadSample() {
        android.content.res.AssetManager assets = getApplicationContext().getAssets();
        load(target -> {
            try (InputStream in = assets.open("contoh.m3u")) {
                Source.copy(in, target);
            }
        }, "");
    }

    /**
     * Ambil sumber baru lalu muat. Daftar lama baru diganti setelah yang baru terbukti berisi kanal.
     * fetch null = muat ulang file yang tersimpan.
     */
    private void load(Fetch fetch, String url) {
        status.setText(R.string.loading);
        File current = playlistFile();
        File incoming = new File(getFilesDir(), "playlist.tmp");
        String favorites = new File(getFilesDir(), "favorit.txt").getPath();
        SharedPreferences prefs = prefs();
        WORKER.execute(() -> {
            String error = null;
            try {
                if (fetch != null) fetch.into(incoming);
                File file = fetch != null ? incoming : current;
                if (Core.load(file.getPath(), favorites) == 0) {
                    error = getString(R.string.not_playlist);
                } else if (fetch != null) {
                    if (!incoming.renameTo(current)) throw new IOException("Playlist gagal disimpan");
                    prefs.edit().putString("url", url).apply();
                }
            } catch (IOException | RuntimeException e) {
                error = e.getMessage() != null ? e.getMessage() : e.toString();
            } finally {
                incoming.delete();
            }
            String message = error;
            main.post(() -> {
                if (isDestroyed()) return;
                if (message == null && fetch != null) {
                    group = null;
                    onlyFavorites = false;
                }
                refresh();
                if (message != null) {
                    new AlertDialog.Builder(this)
                            .setTitle(R.string.load_failed)
                            .setMessage(message)
                            .setPositiveButton(android.R.string.ok, null)
                            .show();
                }
            });
        });
    }

    private File playlistFile() {
        return new File(getFilesDir(), "playlist.m3u");
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("sumber", MODE_PRIVATE);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** Baris dibuat hanya untuk yang tampak di layar; isinya diambil langsung dari Rust. */
    private final class Channels extends BaseAdapter {
        private int size;

        void show(int newSize) {
            size = newSize;
            notifyDataSetChanged();
        }

        @Override public int getCount() { return size; }
        @Override public Object getItem(int position) { return position; }
        @Override public long getItemId(int position) { return position; }

        @Override
        public View getView(int position, View recycled, ViewGroup parent) {
            LinearLayout row = (LinearLayout) recycled;
            if (row == null) {
                row = new LinearLayout(MainActivity.this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setMinimumHeight(dp(60));
                row.setPadding(dp(8), dp(8), dp(8), dp(8));
                TextView name = new TextView(MainActivity.this);
                name.setTextSize(17);
                name.setTextColor(0xFFFFFFFF);
                name.setSingleLine();
                name.setEllipsize(TextUtils.TruncateAt.END);
                TextView detail = new TextView(MainActivity.this);
                detail.setTextSize(13);
                detail.setSingleLine();
                row.addView(name);
                row.addView(detail);
            }
            String[] item = Core.item(position);
            TextView name = (TextView) row.getChildAt(0);
            TextView detail = (TextView) row.getChildAt(1);
            if (item == null) {
                name.setText("");
                detail.setText("");
            } else {
                name.setText(item[Core.FAVORITE].isEmpty() ? item[Core.NAME] : "★ " + item[Core.NAME]);
                detail.setText(item[Core.GROUP]);
            }
            return row;
        }
    }
}
