package com.freetts.test;

import com.freetts.core.Engine;
import com.freetts.core.Pcm;

import java.io.ByteArrayOutputStream;
import java.io.FileOutputStream;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * Replays the service's streaming path on the desktop: a producer thread synthesises one sentence
 * at a time into a small bounded queue, the consumer chops it into callback-sized buffers. The
 * concatenated bytes must equal the reference PCM exactly, which is what "spoken to the end with
 * nothing missing" means.
 */
public final class StreamTest {

    private static final class Chunk {
        final short[] pcm;
        Chunk(short[] pcm) {
            this.pcm = pcm;
        }
    }

    public static void main(String[] args) throws Exception {
        String dataDir = args[0];
        String textFile = args[1];
        String outFile = args[2];
        int maxBufferBytes = Integer.parseInt(args[3]);
        int queueChunks = Integer.parseInt(args[4]);

        final String text = new String(java.nio.file.Files.readAllBytes(
                java.nio.file.Paths.get(textFile)), "UTF-8").trim();
        final Engine engine = new Engine(new DirRes(dataDir), "kevin16");

        final ArrayBlockingQueue<Chunk> queue = new ArrayBlockingQueue<Chunk>(queueChunks);
        final Chunk poison = new Chunk(null);

        Thread producer = new Thread(new Runnable() {
            public void run() {
                try {
                    engine.speak(text, new Engine.Sink() {
                        public boolean onPcm(short[] pcm, int[] rs, int[] re, int[] rf, int n) {
                            try {
                                queue.put(new Chunk(pcm));
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                return false;
                            }
                            return true;
                        }
                    });
                } finally {
                    try {
                        queue.put(poison);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
        }, "stream-producer");
        producer.setDaemon(true);
        producer.start();

        int maxSamples = Math.max(128, (maxBufferBytes / 2) & ~1);
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        int buffers = 0;
        long frames = 0;
        while (true) {
            Chunk c = queue.poll(200, TimeUnit.MILLISECONDS);
            if (c == null) {
                continue;
            }
            if (c == poison) {
                break;
            }
            short[] pcm = c.pcm;
            int off = 0;
            while (off < pcm.length) {
                int n = Math.min(pcm.length - off, maxSamples);
                byte[] bytes = new byte[n * 2];
                Pcm.toLittleEndian16(pcm, off, n, bytes);
                all.write(bytes, 0, bytes.length);
                buffers++;
                off += n;
            }
            frames += pcm.length;
        }
        byte[] out = all.toByteArray();
        FileOutputStream fo = new FileOutputStream(outFile);
        fo.write(out);
        fo.close();
        System.out.println("buffers " + buffers + " samples " + (out.length / 2)
                + " seconds " + String.format("%.1f", out.length / 2.0 / 16000.0));
    }
}
