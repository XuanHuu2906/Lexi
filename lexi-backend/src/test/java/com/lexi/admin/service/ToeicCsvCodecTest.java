package com.lexi.admin.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ToeicCsvCodecTest {

  @Test
  void shouldParseQuotedFieldsWithEmbeddedDelimitersAndQuotes() {
    List<String> fields = ToeicCsvCodec.parseLine(
        "\"negotiate; bargain\";\"đàm phán, \"\"thương lượng\"\"\";\"business\"");

    assertThat(fields).containsExactly(
        "negotiate; bargain",
        "đàm phán, \"thương lượng\"",
        "business");
  }

  @Test
  void shouldSupportCommaAndTabDelimiters() {
    assertThat(ToeicCsvCodec.parseLine("assurance,sự đảm bảo,office"))
        .containsExactly("assurance", "sự đảm bảo", "office");
    assertThat(ToeicCsvCodec.parseLine("assurance\tsự đảm bảo\toffice"))
        .containsExactly("assurance", "sự đảm bảo", "office");
  }

  @Test
  void shouldNeutralizeSpreadsheetFormulaInjectionOnExport() {
    assertThat(ToeicCsvCodec.formatCell("=HYPERLINK(\"http://evil\")"))
        .startsWith("\"'=");
    assertThat(ToeicCsvCodec.formatCell("+1+1")).isEqualTo("'+1+1");
    assertThat(ToeicCsvCodec.formatCell("-cmd")).isEqualTo("'-cmd");
    assertThat(ToeicCsvCodec.formatCell("@SUM(A1)")).isEqualTo("'@SUM(A1)");
  }

  @Test
  void shouldRoundTripFormattedRowWithSpecialCharacters() {
    String csvRow = ToeicCsvCodec.formatRow("term;1", "nghĩa \"chính\"", "group;A");
    List<String> parsed = ToeicCsvCodec.parseLine(csvRow);

    assertThat(parsed).containsExactly("term;1", "nghĩa \"chính\"", "group;A");
  }
}
