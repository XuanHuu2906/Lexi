package com.lexi.skills.pronunciation;

import com.lexi.common.error.UnprocessableEntityException;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

/**
 * Validates and parses a RIFF/WAVE container matching Lexi's native audio contract:
 * 16 kHz, mono, signed 16-bit PCM, max 5 MiB, max 60 seconds.
 */
public final class WavParser {

  public static final int MAX_WAV_BYTES = 5 * 1024 * 1024;
  public static final int REQUIRED_SAMPLE_RATE = 16_000;
  public static final int REQUIRED_CHANNELS = 1;
  public static final int REQUIRED_BITS_PER_SAMPLE = 16;
  public static final int REQUIRED_BYTES_PER_SECOND = 32_000;
  public static final int REQUIRED_BLOCK_ALIGN = 2;
  public static final int MAX_DURATION_SECONDS = 60;

  public record ParsedWav(
      int sampleRate,
      int bitsPerSample,
      int channels,
      double durationSeconds,
      byte[] pcmData
  ) {
  }

  private WavParser() {
  }

  public static ParsedWav parse(byte[] bytes) {
    if (bytes == null
        || bytes.length < 44
        || bytes.length > MAX_WAV_BYTES
        || !asciiEquals(bytes, 0, "RIFF")
        || !asciiEquals(bytes, 8, "WAVE")) {
      throw invalid();
    }

    long riffSize = readUInt32LE(bytes, 4);
    if (riffSize + 8L != bytes.length) {
      throw invalid();
    }

    int offset = 12;
    boolean hasFormat = false;
    byte[] pcmData = null;

    while (offset < bytes.length) {
      if (bytes.length - offset < 8) {
        throw invalid();
      }
      String chunkId = new String(bytes, offset, 4, StandardCharsets.US_ASCII);
      long chunkSizeLong = readUInt32LE(bytes, offset + 4);
      int start = offset + 8;
      if (chunkSizeLong > bytes.length - start) {
        throw invalid();
      }
      int chunkSize = (int) chunkSizeLong;
      int end = start + chunkSize;

      // RIFF chunks require an extra padding byte when size is odd
      if ((chunkSize % 2) == 1 && end == bytes.length) {
        throw invalid();
      }

      if ("fmt ".equals(chunkId)) {
        if (hasFormat || chunkSize < 16) {
          throw invalid();
        }
        int audioFormat = readUInt16LE(bytes, start);
        int channels = readUInt16LE(bytes, start + 2);
        long sampleRate = readUInt32LE(bytes, start + 4);
        long bytesPerSecond = readUInt32LE(bytes, start + 8);
        int blockAlign = readUInt16LE(bytes, start + 12);
        int bitsPerSample = readUInt16LE(bytes, start + 14);

        if (audioFormat != 1
            || channels != REQUIRED_CHANNELS
            || sampleRate != REQUIRED_SAMPLE_RATE
            || bytesPerSecond != REQUIRED_BYTES_PER_SECOND
            || blockAlign != REQUIRED_BLOCK_ALIGN
            || bitsPerSample != REQUIRED_BITS_PER_SAMPLE) {
          throw invalid();
        }
        hasFormat = true;
      } else if ("data".equals(chunkId)) {
        if (pcmData != null) {
          throw invalid();
        }
        pcmData = Arrays.copyOfRange(bytes, start, end);
      }

      offset = end + (chunkSize % 2);
    }

    if (!hasFormat || pcmData == null || pcmData.length == 0 || (pcmData.length % 2) != 0) {
      throw invalid();
    }

    double durationSeconds = (double) pcmData.length / REQUIRED_BYTES_PER_SECOND;
    if (durationSeconds > MAX_DURATION_SECONDS) {
      throw new UnprocessableEntityException(
          "Audio duration exceeds maximum allowed 60 seconds");
    }

    return new ParsedWav(
        REQUIRED_SAMPLE_RATE,
        REQUIRED_BITS_PER_SAMPLE,
        REQUIRED_CHANNELS,
        durationSeconds,
        pcmData);
  }

  private static UnprocessableEntityException invalid() {
    return new UnprocessableEntityException(
        "Invalid WAV: expected 16 kHz mono 16-bit PCM");
  }

  private static boolean asciiEquals(byte[] bytes, int offset, String expected) {
    return expected.equals(new String(bytes, offset, expected.length(), StandardCharsets.US_ASCII));
  }

  private static int readUInt16LE(byte[] bytes, int offset) {
    return ByteBuffer.wrap(bytes, offset, 2)
        .order(ByteOrder.LITTLE_ENDIAN)
        .getShort() & 0xFFFF;
  }

  private static long readUInt32LE(byte[] bytes, int offset) {
    return ByteBuffer.wrap(bytes, offset, 4)
        .order(ByteOrder.LITTLE_ENDIAN)
        .getInt() & 0xFFFFFFFFL;
  }
}
