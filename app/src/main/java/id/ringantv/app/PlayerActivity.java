package id.ringantv.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.Toast;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultLoadControl;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;
import androidx.media3.ui.PlayerView;

import java.util.Collections;
import java.util.Locale;

/** Pemutar layar penuh. Tombol atas/bawah atau CH+/CH- mengganti kanal. */
@SuppressLint("UnsafeOptInUsageError")
public class PlayerActivity extends Activity {
    static final String POSITION = "position";
    private static final int MAX_RETRIES = 5;

    private final Handler main = new Handler(Looper.getMainLooper());
    private PlayerView view;
    private ExoPlayer player;
    private int position;
    private int retries;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        position = (state != null ? state : getIntent().getExtras()).getInt(POSITION);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new PlayerView(this);
        view.setBackgroundColor(0xFF000000);
        view.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        view.setShowNextButton(false);
        view.setShowPreviousButton(false);
        view.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        setContentView(view);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt(POSITION, position);
    }

    @Override
    protected void onStart() {
        super.onStart();
        play();
    }

    @Override
    protected void onStop() {
        super.onStop();
        release();
    }

    private void play() {
        release();
        String[] channel = Core.item(position);
        if (channel == null) {
            finish();
            return;
        }
        setTitle(channel[Core.NAME]);

        String agent = channel[Core.USER_AGENT];
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(agent.isEmpty() ? "RinganTV" : agent)
                .setAllowCrossProtocolRedirects(true);
        if (!channel[Core.REFERER].isEmpty()) {
            http.setDefaultRequestProperties(Collections.singletonMap("Referer", channel[Core.REFERER]));
        }
        // Mulai memutar setelah 1 detik data terkumpul supaya ganti kanal terasa cepat.
        DefaultLoadControl buffer = new DefaultLoadControl.Builder()
                .setBufferDurationsMs(15000, 50000, 1000, 2500)
                .build();
        player = new ExoPlayer.Builder(this)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .setLoadControl(buffer)
                .build();
        player.addListener(new Player.Listener() {
            @Override
            public void onPlaybackStateChanged(int state) {
                if (state == Player.STATE_READY) retries = 0;
            }

            @Override
            public void onPlayerError(PlaybackException error) {
                retry(error);
            }
        });
        view.setPlayer(player);

        MediaItem.Builder item = new MediaItem.Builder().setUri(channel[Core.URL]);
        if (channel[Core.URL].toLowerCase(Locale.ROOT).contains("m3u8")) {
            item.setMimeType(MimeTypes.APPLICATION_M3U8);
        }
        player.setMediaItem(item.build());
        player.prepare();
        player.play();
        Toast.makeText(this, channel[Core.NAME], Toast.LENGTH_SHORT).show();
    }

    /** Siaran putus: sambung ulang dengan jeda 1, 2, 4, 8, 16 detik. */
    private void retry(PlaybackException error) {
        if (error.errorCode == PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW) {
            player.seekToDefaultPosition();
            player.prepare();
            return;
        }
        if (retries >= MAX_RETRIES) {
            Toast.makeText(this, getString(R.string.play_failed, error.getErrorCodeName()),
                    Toast.LENGTH_LONG).show();
            return;
        }
        main.postDelayed(() -> {
            if (player != null) player.prepare();
        }, 1000L << retries++);
    }

    private void release() {
        main.removeCallbacksAndMessages(null);
        if (player != null) {
            view.setPlayer(null);
            player.release();
            player = null;
        }
    }

    private void change(int step) {
        if (Core.item(position + step) == null) return;
        position += step;
        retries = 0;
        play();
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        int step = 0;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_CHANNEL_UP: step = 1; break;
            case KeyEvent.KEYCODE_CHANNEL_DOWN: step = -1; break;
            case KeyEvent.KEYCODE_DPAD_UP: if (!view.isControllerFullyVisible()) step = 1; break;
            case KeyEvent.KEYCODE_DPAD_DOWN: if (!view.isControllerFullyVisible()) step = -1; break;
            default: break;
        }
        if (step == 0) return super.dispatchKeyEvent(event);
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) change(step);
        return true;
    }
}
