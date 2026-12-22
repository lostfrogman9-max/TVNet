package id.ringantv.app;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/** Mengambil playlist dari internet atau file ke penyimpanan aplikasi. */
final class Source {
    private static final long MAX_BYTES = 300L * 1024 * 1024;

    private Source() {}

    static String xtreamUrl(String server, String user, String password) {
        String base = server.trim();
        if (!base.contains("://")) base = "http://" + base;
        while (base.endsWith("/")) base = base.substring(0, base.length() - 1);
        try {
            return base + "/get.php?username=" + URLEncoder.encode(user.trim(), "UTF-8")
                    + "&password=" + URLEncoder.encode(password.trim(), "UTF-8")
                    + "&type=m3u_plus&output=ts";
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    static void download(String address, File target) throws IOException {
        URL url = new URL(address.trim());
        for (int hop = 0; hop < 6; hop++) {
            String scheme = url.getProtocol();
            if (!scheme.equals("http") && !scheme.equals("https")) {
                throw new IOException("Alamat harus diawali http:// atau https://");
            }
            HttpURLConnection http = (HttpURLConnection) url.openConnection();
            try {
                http.setConnectTimeout(15000);
                http.setReadTimeout(30000);
                http.setInstanceFollowRedirects(false);
                http.setRequestProperty("User-Agent", "RinganTV");
                int code = http.getResponseCode();
                String location = http.getHeaderField("Location");
                if (code >= 300 && code < 400 && location != null) {
                    url = new URL(url, location);
                    continue;
                }
                if (code != 200) throw new IOException("Server menjawab kode " + code);
                try (InputStream in = http.getInputStream()) {
                    copy(in, target);
                }
                return;
            } finally {
                http.disconnect();
            }
        }
        throw new IOException("Terlalu banyak pengalihan alamat");
    }

    static void copy(InputStream in, File target) throws IOException {
        try (OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[65536];
            long total = 0;
            int n;
            while ((n = in.read(buffer)) > 0) {
                total += n;
                if (total > MAX_BYTES) throw new IOException("Playlist lebih dari 300 MB");
                out.write(buffer, 0, n);
            }
        }
    }
}
