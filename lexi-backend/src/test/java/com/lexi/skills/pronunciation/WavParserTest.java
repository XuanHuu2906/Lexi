package com.lexi.skills.pronunciation;

import com.lexi.common.error.UnprocessableEntityException;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WavParserTest {

  static byte[] buildPcmWav(int sampleRate, int channels, int bitsPerSample, int pcmByteCount) {
    int blockAlign = channels * (bitsPerSample / 8);
    int byteRate = sampleRate * blockAlign;
    int totalLength = 44 + pcmByteCount;

    ByteBuffer buf = ByteBuffer.allocate(totalLength).order(ByteOrder.LITTLE_ENDIAN);
    buf.put("RIFF".getBytes(StandardCharsets.US_ASCII));
    buf.putInt(totalLength - 8);
    buf.put("WAVE".getBytes(StandardCharsets.US_ASCII));
    buf.put("fmt ".getBytes(StandardCharsets.US_ASCII));
    buf.putInt(16);
    buf.putShort((short) 1); // PCM
    buf.putShort((short) channels);
    buf.putInt(sampleRate);
    buf.putInt(byteRate);
    buf.putShort((short) blockAlign);
    buf.putShort((short) bitsPerSample);
    buf.put("data".getBytes(StandardCharsets.US_ASCII));
    buf.putInt(pcmByteCount);
    return buf.array();
  }

  @Test
  void shouldParseValid16kMonoPcm16Wav() {
    byte[] wav = buildPcmWav(16_000, 1, 16, 32_000); // 1.0 second

    WavParser.ParsedWav parsed = WavParser.parse(wav);

    assertThat(parsed.sampleRate()).isEqualTo(16_000);
    assertThat(parsed.channels()).isEqualTo(1);
    assertThat(parsed.bitsPerSample()).isEqualTo(16);
    assertThat(parsed.durationSeconds()).isEqualTo(1.0);
    assertThat(parsed.pcmData()).hasSize(32_000);
  }

  @Test
  void shouldRejectNonWavGarbageBytes() {
    assertThatThrownBy(() -> WavParser.parse("not a wav file".getBytes(StandardCharsets.UTF_8)))
        .isInstanceOf(UnprocessableEntityException.class);
  }

  @Test
  void shouldRejectWrongSampleRateOrStereo() {
    byte[] stereo = buildPcmWav(16_000, 2, 16, 32_000);
    byte[] rate44k = buildPcmWav(44_100, 1, 16, 32_000);

    assertThatThrownBy(() -> WavParser.parse(stereo))
        .isInstanceOf(UnprocessableEntityException.class);
    assertThatThrownBy(() -> WavParser.parse(rate44k))
        .isInstanceOf(UnprocessableEntityException.class);
  }

  @Test
  void shouldRejectAudioExceeding60Seconds() {
    byte[] tooLong = buildPcmWav(16_000, 1, 16, 61 * 32_000);

    assertThatThrownBy(() -> WavParser.parse(tooLong))
        .isInstanceOf(UnprocessableEntityException.class)
        .hasMessageContaining("60 seconds");
  }
}
