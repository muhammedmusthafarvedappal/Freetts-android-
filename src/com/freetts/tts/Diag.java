package com.freetts.tts;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.RandomAccessFile;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A small, capped log of what the engine is asked and what it answers, kept in the app's own
 * files directory so it can be shared from the app with one tap.
 *
 * <p>Nothing here may throw, and nothing here may block a caller: every log call only hands a
 * string to one background writer thread. That keeps the binder callbacks - onBind especially -
 * free of any filesystem work.</p>
 */
final class Diag {
    private static final String TAG = "FreeTTS";
    static final String FILE = "freetts-engine.log";
    static final String OLD_FILE = "freetts-engine.old.log";
    private static final long MAX_BYTES = 256 * 1024;
    private static final int SHARE_LIMIT = 180000;

    private static final BlockingQueue<String> QUEUE = new ArrayBlockingQueue<String>(2048);
    private static final AtomicInteger PENDING = new AtomicInteger();
    private static volatile Context appContext;
    private static volatile Thread writer;

    private Diag() {
    }

    private static void ensureWriter() {
        if (writer != null) {
            return;
        }
        synchronized (Diag.class) {
            if (writer != null) {
                return;
            }
            Thread t = new Thread(new Runnable() {
                public void run() {
                    drainForever();
                }
            }, "freetts-log");
            t.setDaemon(true);
            writer = t;
            t.start();
        }
    }

    private static void drainForever() {
        StringBuilder batch = new StringBuilder();
        while (true) {
            try {
                String first = QUEUE.poll(500, TimeUnit.MILLISECONDS);
                if (first == null) {
                    continue;
                }
                batch.setLength(0);
                batch.append(stamp()).append("  ").append(first).append('\n');
                String next;
                int guard = 0;
                while ((next = QUEUE.poll()) != null && guard++ < 512) {
                    batch.append(stamp()).append("  ").append(next).append('\n');
                }
                write(appContext, batch.toString());
                PENDING.addAndGet(-(countLines(batch)));
            } catch (Throwable t) {
                Log.e(TAG, "log writer failed", t);
            }
        }
    }

    private static String stamp() {
        try {
            return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US).format(new Date());
        } catch (Throwable t) {
            return "?";
        }
    }

    private static int countLines(CharSequence s) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) {
            if (s.charAt(i) == '\n') {
                n++;
            }
        }
        return n;
    }

    /** Hands a line to the writer. Never blocks, never throws. */
    static void log(Context ctx, String message) {
        if (message == null) {
            return;
        }
        try {
            if (ctx != null && appContext == null) {
                appContext = ctx.getApplicationContext() == null ? ctx : ctx.getApplicationContext();
            }
            if (appContext == null) {
                return;
            }
            ensureWriter();
            if (QUEUE.offer(message)) {
                PENDING.incrementAndGet();
            }
        } catch (Throwable t) {
            Log.e(TAG, "could not queue a log line", t);
        }
    }

    static void logThrowable(Context ctx, String where, Throwable t) {
        if (t == null) {
            return;
        }
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(where).append(" threw ").append(t.getClass().getName());
            if (t.getMessage() != null) {
                sb.append(": ").append(t.getMessage());
            }
            sb.append('\n');
            for (StackTraceElement e : t.getStackTrace()) {
                sb.append("    at ").append(e.toString()).append('\n');
                if (sb.length() > 4000) {
                    break;
                }
            }
            log(ctx, sb.toString());
        } catch (Throwable ignored) {
            // nothing to do
        }
    }

    private static void write(Context ctx, String text) {
        if (ctx == null || text == null || text.length() == 0) {
            return;
        }
        try {
            File d = ctx.getFilesDir();
            if (d == null) {
                return;
            }
            if (!d.exists()) {
                d.mkdirs();
            }
            File f = new File(d, FILE);
            if (f.length() > MAX_BYTES) {
                File old = new File(d, OLD_FILE);
                if (old.exists()) {
                    old.delete();
                }
                f.renameTo(old);
                f = new File(d, FILE);
            }
            FileOutputStream out = new FileOutputStream(f, true);
            try {
                out.write(text.getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable t) {
            Log.e(TAG, "could not write the log", t);
        }
    }

    /** Waits briefly for queued lines to land, then returns the whole log. */
    static String read(Context ctx) {
        try {
            long deadline = System.currentTimeMillis() + 800;
            while (PENDING.get() > 0 && System.currentTimeMillis() < deadline) {
                Thread.sleep(20);
            }
            File d = ctx.getFilesDir();
            if (d == null) {
                return "";
            }
            File old = new File(d, OLD_FILE);
            File cur = new File(d, FILE);
            StringBuilder sb = new StringBuilder();
            if (old.exists()) {
                sb.append(readFile(old, 60000));
            }
            if (cur.exists()) {
                sb.append(readFile(cur, SHARE_LIMIT));
            }
            String s = sb.toString();
            if (s.length() > SHARE_LIMIT) {
                s = s.substring(s.length() - SHARE_LIMIT);
            }
            return s;
        } catch (Throwable t) {
            return "could not read the log: " + t;
        }
    }

    private static String readFile(File f, int limit) {
        try {
            RandomAccessFile raf = new RandomAccessFile(f, "r");
            try {
                long len = raf.length();
                long start = len > limit ? len - limit : 0;
                raf.seek(start);
                byte[] buf = new byte[(int) (len - start)];
                raf.readFully(buf);
                return new String(buf, "UTF-8");
            } finally {
                raf.close();
            }
        } catch (Throwable t) {
            return "";
        }
    }

    static void clear(Context ctx) {
        try {
            File d = ctx.getFilesDir();
            if (d == null) {
                return;
            }
            new File(d, FILE).delete();
            new File(d, OLD_FILE).delete();
        } catch (Throwable ignored) {
            // nothing to do
        }
    }
}
