package com.lexi.admin.service;

import com.lexi.admin.domain.AuditAction;
import com.lexi.admin.dto.AdminWordResponse;
import com.lexi.admin.dto.CreateAdminWordRequest;
import com.lexi.admin.dto.ExportAdminWordsResponse;
import com.lexi.admin.dto.ImportAdminWordsRequest;
import com.lexi.admin.dto.ImportAdminWordsResponse;
import com.lexi.admin.dto.UpdateAdminWordRequest;
import com.lexi.common.api.PageResponse;
import com.lexi.common.error.ConflictException;
import com.lexi.common.error.ResourceNotFoundException;
import com.lexi.security.jwt.CurrentUser;
import com.lexi.words.domain.ToeicWord;
import com.lexi.words.repository.ToeicWordRepository;
import com.lexi.words.service.TermNormalizer;
import io.github.thibaultmeyer.cuid.CUID;
import jakarta.persistence.criteria.Predicate;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class AdminWordsService {

  private final ToeicWordRepository toeicWordRepository;
  private final AuditService auditService;
  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;

  public AdminWordsService(
      ToeicWordRepository toeicWordRepository,
      AuditService auditService,
      JdbcTemplate jdbcTemplate,
      Clock clock) {
    this.toeicWordRepository = toeicWordRepository;
    this.auditService = auditService;
    this.jdbcTemplate = jdbcTemplate;
    this.clock = clock;
  }

  @Transactional(readOnly = true)
  public PageResponse<AdminWordResponse> list(
      String group,
      String search,
      int page,
      int limit) {
    int safePage = Math.max(1, page);
    int safeLimit = Math.max(1, Math.min(100, limit));

    Specification<ToeicWord> spec = (root, ignored, cb) -> {
      List<Predicate> predicates = new ArrayList<>();
      if (group != null && !group.isBlank()) {
        predicates.add(cb.equal(root.get("group"), group.trim()));
      }
      if (search != null && !search.isBlank()) {
        String escaped = search.trim().toLowerCase(Locale.ROOT)
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_");
        String pattern = "%" + escaped + "%";
        predicates.add(cb.or(
            cb.like(cb.lower(root.get("display")), pattern, '\\'),
            cb.like(cb.lower(root.get("term")), pattern, '\\'),
            cb.like(cb.lower(root.get("meaning")), pattern, '\\')));
      }
      return cb.and(predicates.toArray(Predicate[]::new));
    };

    Page<ToeicWord> result = toeicWordRepository.findAll(
        spec,
        PageRequest.of(safePage - 1, safeLimit, Sort.by(Sort.Direction.DESC, "updatedAt", "id")));

    return new PageResponse<>(
        result.getContent().stream().map(AdminWordResponse::from).toList(),
        result.getTotalElements(),
        safePage,
        safeLimit);
  }

  @Transactional
  public AdminWordResponse create(CurrentUser actor, CreateAdminWordRequest request) {
    String rawWord = request.word().trim();
    String term = TermNormalizer.normalize(rawWord);
    if (term.isEmpty()) {
      throw new ConflictException("Từ không hợp lệ.");
    }
    if (toeicWordRepository.existsByTerm(term)) {
      throw new ConflictException("Từ \"" + term + "\" đã tồn tại trong danh sách.");
    }

    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    String group = (request.group() != null && !request.group().isBlank())
        ? request.group().trim()
        : null;

    ToeicWord saved;
    try {
      saved = toeicWordRepository.saveAndFlush(new ToeicWord(
          CUID.randomCUID1().toString(),
          rawWord,
          null,
          null,
          request.meaning().trim(),
          group,
          now));
    } catch (DataIntegrityViolationException ex) {
      throw new ConflictException("Từ \"" + term + "\" đã tồn tại trong danh sách.");
    }

    auditService.record(
        actor,
        AuditAction.CREATE,
        "Từ: " + rawWord,
        null,
        null,
        rawWord + " — " + (saved.getMeaning() != null ? saved.getMeaning() : ""));

    return AdminWordResponse.from(saved);
  }

  @Transactional
  public AdminWordResponse update(CurrentUser actor, String id, UpdateAdminWordRequest request) {
    ToeicWord existing = toeicWordRepository.findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy từ."));

    String beforeSummary = (existing.getDisplay() != null ? existing.getDisplay() : existing.getTerm())
        + " — " + (existing.getMeaning() != null ? existing.getMeaning() : "");

    boolean updateWord = request.word() != null;
    if (updateWord) {
      String term = TermNormalizer.normalize(request.word().trim());
      if (term.isEmpty()) {
        throw new ConflictException("Từ không hợp lệ.");
      }
      if (!term.equals(existing.getTerm()) && toeicWordRepository.existsByTerm(term)) {
        throw new ConflictException("Từ \"" + term + "\" đã tồn tại trong danh sách.");
      }
    }

    LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
    String group = (request.group() != null && !request.group().isBlank())
        ? request.group().trim()
        : null;

    existing.updateDetails(
        request.word(),
        request.meaning() != null ? request.meaning().trim() : null,
        group,
        updateWord,
        request.meaning() != null,
        request.group() != null,
        now);

    try {
      toeicWordRepository.flush();
    } catch (DataIntegrityViolationException ex) {
      throw new ConflictException("Từ đã tồn tại trong danh sách.");
    }

    String afterLabel = existing.getDisplay() != null ? existing.getDisplay() : existing.getTerm();
    auditService.record(
        actor,
        AuditAction.UPDATE,
        "Từ: " + afterLabel,
        null,
        beforeSummary,
        afterLabel + " — " + (existing.getMeaning() != null ? existing.getMeaning() : ""));

    return AdminWordResponse.from(existing);
  }

  @Transactional
  public Map<String, Boolean> remove(CurrentUser actor, String id) {
    ToeicWord existing = toeicWordRepository.findById(id)
        .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy từ."));

    String label = existing.getDisplay() != null ? existing.getDisplay() : existing.getTerm();
    String beforeSummary = label + " — " + (existing.getMeaning() != null ? existing.getMeaning() : "");

    toeicWordRepository.delete(existing);
    toeicWordRepository.flush();

    auditService.record(
        actor,
        AuditAction.DELETE,
        "Từ: " + label,
        null,
        beforeSummary,
        null);

    return Map.of("deleted", true);
  }

  @Transactional
  public ImportAdminWordsResponse importWords(CurrentUser actor, ImportAdminWordsRequest request) {
    boolean commit = request.commit() == null || request.commit();
    List<ImportAdminWordsResponse.CsvRowPreview> rows = parseCsvRows(request.text());
    List<ImportAdminWordsResponse.CsvRowPreview> valid = rows.stream()
        .filter(ImportAdminWordsResponse.CsvRowPreview::ok)
        .toList();

    int realInserted = 0;
    if (commit && !valid.isEmpty()) {
      LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneOffset.UTC);
      Timestamp ts = Timestamp.valueOf(now);
      for (ImportAdminWordsResponse.CsvRowPreview row : valid) {
        String term = TermNormalizer.normalize(row.word());
        int inserted = jdbcTemplate.update(
            """
                INSERT INTO toeic_words (id, term, display, meaning, "group", "createdAt", "updatedAt")
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (term) DO NOTHING
                """,
            CUID.randomCUID1().toString(),
            term,
            row.word(),
            row.meaning(),
            row.group(),
            ts,
            ts);
        realInserted += inserted;
      }

      if (realInserted > 0) {
        auditService.record(
            actor,
            AuditAction.IMPORT,
            "Word list (+" + realInserted + " từ)",
            null,
            null,
            realInserted + " từ mới");
      }
    }

    return new ImportAdminWordsResponse(
        rows,
        commit ? realInserted : 0,
        rows.size() - (commit ? realInserted : valid.size()),
        commit && realInserted > 0);
  }

  @Transactional
  public ExportAdminWordsResponse exportWords(CurrentUser actor) {
    List<ToeicWord> rows = toeicWordRepository.findAll(
        Sort.by(Sort.Direction.DESC, "updatedAt", "id"));

    String csv = rows.stream()
        .map(w -> ToeicCsvCodec.formatRow(
            w.getDisplay() != null ? w.getDisplay() : w.getTerm(),
            w.getMeaning() != null ? w.getMeaning() : "",
            w.getGroup() != null ? w.getGroup() : ""))
        .collect(Collectors.joining("\n"));

    auditService.record(
        actor,
        AuditAction.EXPORT,
        "Xuất Word list (" + rows.size() + " từ)",
        null,
        null,
        null);

    return new ExportAdminWordsResponse(csv, rows.size());
  }

  private List<ImportAdminWordsResponse.CsvRowPreview> parseCsvRows(String text) {
    String[] rawLines = text.split("\\r?\\n");
    List<String> lines = new ArrayList<>();
    for (String line : rawLines) {
      String trimmed = line.trim();
      if (!trimmed.isEmpty()) {
        lines.add(trimmed);
      }
    }

    Set<String> candidateTerms = new HashSet<>();
    List<List<String>> parsedLines = new ArrayList<>(lines.size());
    for (String line : lines) {
      List<String> parts = ToeicCsvCodec.parseLine(line);
      parsedLines.add(parts);
      if (!parts.isEmpty()) {
        String normalized = TermNormalizer.normalize(parts.get(0));
        if (!normalized.isEmpty()) {
          candidateTerms.add(normalized);
        }
      }
    }

    Set<String> existingTerms = candidateTerms.isEmpty()
        ? Set.of()
        : toeicWordRepository.findAllByTermIn(candidateTerms)
            .stream()
            .map(ToeicWord::getTerm)
            .collect(Collectors.toSet());

    Set<String> seenInFile = new HashSet<>();
    List<ImportAdminWordsResponse.CsvRowPreview> previews = new ArrayList<>(lines.size());

    for (int i = 0; i < lines.size(); i++) {
      List<String> parts = parsedLines.get(i);
      String word = !parts.isEmpty() ? parts.get(0) : "";
      String meaning = parts.size() >= 2 ? parts.get(1) : "";
      String group = parts.size() >= 3 && !parts.get(2).isBlank() ? parts.get(2) : "Chưa phân nhóm";
      String term = TermNormalizer.normalize(word);

      boolean ok = true;
      String err = "";
      if (word.isBlank() || meaning.isBlank() || term.isEmpty()) {
        ok = false;
        err = "Thiếu từ/nghĩa";
      } else if (existingTerms.contains(term)) {
        ok = false;
        err = "Đã có trong list";
      } else if (!seenInFile.add(term)) {
        ok = false;
        err = "Trùng trong file";
      }

      previews.add(new ImportAdminWordsResponse.CsvRowPreview(
          i + 1,
          lines.get(i),
          word,
          meaning,
          group,
          ok,
          err));
    }

    return previews;
  }
}
