package com.freetts.test;

import com.freetts.core.Engine;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

/**
 * Golden-test runner: synthesises every line of a cases file and writes one raw 16-bit
 * little-endian PCM file per case, so it can be compared with the Python reference.
 *
 * <p>usage: Golden &lt;dataDir&gt; &lt;voiceId&gt; &lt;casesFile&gt; &lt;outDir&gt; &lt;wpm&gt; &lt;pitchHz&gt; &lt;pitchRange&gt;</p>
 */
public final class Golden {

    public static void main(String[] args) throws Exception {
        String dataDir = args[0];
        String voiceId = args[1];
        String casesFile = args[2];
        String outDir = args[3];
        double wpm = Double.parseDouble(args[4]);
        double pitch = Double.parseDouble(args[5]);
        double range = Double.parseDouble(args[6]);

        List<String> cases = Files.readAllLines(Paths.get(casesFile), StandardCharsets.UTF_8);
        new File(outDir).mkdirs();

        long t0 = System.currentTimeMillis();
        Engine engine = new Engine(new DirRes(dataDir), voiceId);
        long loadMs = System.currentTimeMillis() - t0;
        engine.setRate(wpm);
        engine.setPitch(pitch);
        engine.setPitchRange(range);

        PrintWriter log = new PrintWriter(new OutputStreamWriter(
                new FileOutputStream(new File(outDir, "log.txt")), StandardCharsets.UTF_8));
        log.println("load_ms " + loadMs);
        log.println("sample_rate " + engine.sampleRate());

        int index = 0;
        long totalSamples = 0;
        long totalSynthMs = 0;
        for (String line : cases) {
            if (line.length() == 0) {
                continue;
            }
            final StringBuilder sinkBuf = new StringBuilder();
            final byte[][] out = new byte[1][];
            final java.io.ByteArrayOutputStream buf = new java.io.ByteArrayOutputStream();
            long s0 = System.currentTimeMillis();
            engine.speak(line, new Engine.Sink() {
                public boolean onPcm(short[] pcm, int[] rangeStart, int[] rangeEnd,
                                     int[] rangeFrame, int rangeCount) {
                    for (short v : pcm) {
                        buf.write(v & 0xFF);
                        buf.write((v >> 8) & 0xFF);
                    }
                    return true;
                }
            });
            long ms = System.currentTimeMillis() - s0;
            totalSynthMs += ms;
            byte[] pcm = buf.toByteArray();
            totalSamples += pcm.length / 2;
            String name = String.format("case_%03d.pcm", Integer.valueOf(index));
            FileOutputStream fo = new FileOutputStream(new File(outDir, name));
            fo.write(pcm);
            fo.close();
            log.println("case " + index + " bytes " + pcm.length + " ms " + ms + " text " + line);
            index++;
        }
        log.println("cases " + index);
        log.println("total_samples " + totalSamples);
        log.println("total_synth_ms " + totalSynthMs);
        log.close();
        System.out.println("cases=" + index + " samples=" + totalSamples + " loadMs=" + loadMs
                + " synthMs=" + totalSynthMs);
    }
}
