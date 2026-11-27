package com.sam.nexusbrowser;

import android.content.Context;
import okhttp3.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public class DownloadEngine {
    public interface Listener { void onStatus(String message); }
    private final Context context;
    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true).build();

    public DownloadEngine(Context c) { context = c.getApplicationContext(); }

    // Adaptive first pass: probe byte ranges, then choose a conservative concurrency.
    public void download(String url, String filename, int requestedConnections, Listener listener) {
        ExecutorService coordinator = Executors.newSingleThreadExecutor();
        coordinator.execute(() -> {
            try {
                listener.onStatus("در حال بررسی سرور دانلود…");
                Probe p = probe(url);
                if (!p.ranges || p.length <= 0) {
                    listener.onStatus("سرور چنداتصالی را پشتیبانی نمی‌کند؛ دانلود تک‌اتصالی شروع شد");
                    single(url, filename, listener);
                    return;
                }
                int count = Math.max(16, Math.min(236, requestedConnections));
                // Do not blindly open 236 sockets: start conservatively, capped by file size.
                count = Math.min(count, Math.max(1, (int)(p.length / (2L * 1024 * 1024))));
                count = Math.max(1, count);
                listener.onStatus("سرور Range را پشتیبانی می‌کند؛ شروع با " + count + " اتصال");
                segmented(url, filename, p.length, count, listener);
            } catch (Exception e) {
                listener.onStatus("بررسی چنداتصالی ناموفق بود؛ تلاش برای دانلود معمولی");
                single(url, filename, listener);
            } finally { coordinator.shutdown(); }
        });
    }

    private static class Probe { boolean ranges; long length; }
    private Probe probe(String url) throws Exception {
        Probe p = new Probe();
        Request head = new Request.Builder().url(url).head().build();
        try (Response r = client.newCall(head).execute()) {
            String ar = r.header("Accept-Ranges", "");
            p.ranges = "bytes".equalsIgnoreCase(ar);
            String len = r.header("Content-Length");
            if (len != null) p.length = Long.parseLong(len);
        }
        Request range = new Request.Builder().url(url).header("Range", "bytes=0-0").build();
        try (Response r = client.newCall(range).execute()) {
            if (r.code() == 206) {
                p.ranges = true;
                String cr = r.header("Content-Range");
                if (cr != null && cr.contains("/")) p.length = Long.parseLong(cr.substring(cr.lastIndexOf('/') + 1));
            }
        }
        return p;
    }

    private void segmented(String url, String filename, long length, int parts, Listener listener) throws Exception {
        File dir = context.getExternalFilesDir("downloads");
        if (dir == null) dir = context.getFilesDir();
        if (!dir.exists()) dir.mkdirs();
        File target = new File(dir, safe(filename));
        RandomAccessFile raf = new RandomAccessFile(target, "rw");
        raf.setLength(length); raf.close();

        ExecutorService pool = Executors.newFixedThreadPool(parts);
        List<Future<?>> tasks = new ArrayList<>();
        AtomicLong done = new AtomicLong();
        for (int i = 0; i < parts; i++) {
            final long start = (length * i) / parts;
            final long end = (length * (i + 1)) / parts - 1;
            tasks.add(pool.submit(() -> {
                Request req = new Request.Builder().url(url)
                        .header("Range", "bytes=" + start + "-" + end).build();
                try (Response response = client.newCall(req).execute()) {
                    if (response.code() != 206 || response.body() == null)
                        throw new IOException("سرور پاسخ چندبخشی معتبر نداد");
                    try (InputStream in = response.body().byteStream();
                         RandomAccessFile out = new RandomAccessFile(target, "rw")) {
                        out.seek(start);
                        byte[] buffer = new byte[64 * 1024]; int n;
                        while ((n = in.read(buffer)) != -1) {
                            out.write(buffer, 0, n);
                            long total = done.addAndGet(n);
                            if (total % (2 * 1024 * 1024) < n)
                                listener.onStatus("دانلود: " + (100 * total / length) + "%");
                        }
                    }
                } catch (Exception e) { throw new RuntimeException(e); }
            }));
        }
        pool.shutdown();
        boolean ok = true;
        for (Future<?> f : tasks) try { f.get(); } catch (Exception e) { ok = false; }
        pool.awaitTermination(1, TimeUnit.MINUTES);
        if (!ok) {
            target.delete();
            listener.onStatus("دانلود چنداتصالی ناموفق شد؛ دوباره با روش معمولی تلاش کن");
        } else listener.onStatus("دانلود کامل شد: " + target.getAbsolutePath());
    }

    private void single(String url, String filename, Listener listener) {
        ExecutorService ex = Executors.newSingleThreadExecutor();
        ex.execute(() -> {
            try {
                File dir = context.getExternalFilesDir("downloads");
                if (dir == null) dir = context.getFilesDir();
                if (!dir.exists()) dir.mkdirs();
                File target = new File(dir, safe(filename));
                Request req = new Request.Builder().url(url).build();
                try (Response r = client.newCall(req).execute()) {
                    if (!r.isSuccessful() || r.body() == null) throw new IOException("HTTP " + r.code());
                    try (InputStream in = r.body().byteStream(); FileOutputStream out = new FileOutputStream(target)) {
                        byte[] b = new byte[65536]; int n;
                        while ((n = in.read(b)) != -1) out.write(b, 0, n);
                    }
                }
                listener.onStatus("دانلود کامل شد: " + target.getAbsolutePath());
            } catch (Exception e) { listener.onStatus("دانلود ناموفق: " + e.getMessage()); }
            finally { ex.shutdown(); }
        });
    }
    private String safe(String n) {
        if (n == null || n.trim().isEmpty()) n = "download.bin";
        return n.replaceAll("[\\\\/:*?\"<>|]", "_");
    }
}
