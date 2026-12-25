package android.speech.tts;

public interface SynthesisCallback {
    int start(int sampleRateInHz, int audioFormat, int channelCount);

    int audioAvailable(byte[] buffer, int offset, int length);

    int done();

    int error();

    int getMaxBufferSize();

    int rangeStart(int start, int end, int frame);
}
