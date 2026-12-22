package id.ringantv.app;

import java.io.IOException;

/** Fungsi inti yang ditulis dalam Rust (core/src/android.rs). */
final class Core {
    static final int NAME = 0, GROUP = 1, URL = 2, USER_AGENT = 3, REFERER = 4, FAVORITE = 5;

    static {
        System.loadLibrary("ringantv");
    }

    private Core() {}

    /** Mengembalikan jumlah kanal. 0 berarti file bukan playlist dan daftar lama tetap dipakai. */
    static native int load(String playlistPath, String favoritesPath) throws IOException;

    static native int count();

    static native String[] groups();

    /** group null = semua grup. Hasilnya dibaca lewat item(0..n-1). */
    static native int query(String group, String text, boolean onlyFavorites);

    static native String[] item(int position);

    static native boolean toggleFavorite(int position) throws IOException;
}
