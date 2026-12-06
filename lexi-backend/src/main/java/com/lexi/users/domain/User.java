package com.lexi.users.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.lexi.review.domain.ReviewLog;
import com.lexi.words.domain.Word;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "users")
public class User {

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(name = "provider", nullable = false, columnDefinition = "\"AuthProvider\"")
  private AuthProvider provider;

  @Enumerated(EnumType.STRING)
  @JdbcTypeCode(SqlTypes.NAMED_ENUM)
  @Column(name = "role", nullable = false, columnDefinition = "\"UserRole\"")
  private UserRole role;

  @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
  private List<ReviewLog> reviewLogs = new ArrayList<>();

  @OneToMany(mappedBy = "user", fetch = FetchType.LAZY)
  private List<Word> words = new ArrayList<>();

  @Id
  @Column(name = "id", nullable = false)
  private String id;

  @Column(name = "email", nullable = false, unique = true)
  private String email;

  @Column(name = "\"passwordHash\"")
  private String passwordHash;

  @Column(name = "\"emailVerified\"", nullable = false)
  private boolean emailVerified;

  @Column(name = "\"failedLoginAttempts\"", nullable = false)
  private int failedLoginAttempts;

  @Column(name = "\"lockedUntil\"")
  private LocalDateTime lockedUntil;

  @Column(name = "\"disabledAt\"")
  private LocalDateTime disabledAt;

  @Column(name = "\"disabledReason\"")
  private String disabledReason;

  @Column(name = "\"lastActiveAt\"", nullable = false)
  private LocalDateTime lastActiveAt;

  @Column(name = "\"createdAt\"", nullable = false)
  private LocalDateTime createdAt;

  @Column(name = "\"updatedAt\"", nullable = false)
  private LocalDateTime updatedAt;

  protected User() {
  }

  public User(
      String id,
      String email,
      String passwordHash,
      LocalDateTime now) {

    this.role = UserRole.LEARNER;
    this.id = id;
    this.email = email;
    this.passwordHash = passwordHash;
    this.provider = AuthProvider.LOCAL;
    this.emailVerified = false;
    this.failedLoginAttempts = 0;

    this.lastActiveAt = now;
    this.createdAt = now;
    this.updatedAt = now;
  }

  public List<ReviewLog> getReviewLogs() {
    return reviewLogs;
  }

  public List<Word> getWords() {
    return words;
  }

  public String getId() {
    return id;
  }

  public String getEmail() {
    return email;
  }

  public UserRole getRole() {
    return role;
  }

  public void changeEmail(String email) {

    if (email == null || email.isBlank()) {
      throw new IllegalArgumentException(
          "Email must not be blank");
    }

    this.email = email;
  }

  public AuthProvider getProvider() {
    return provider;
  }

  public LocalDateTime getDisabledAt() {
    return disabledAt;
  }

  public String getDisabledReason() {
    return disabledReason;
  }

  public LocalDateTime getLastActiveAt() {
    return lastActiveAt;
  }

  public void lockAccount(String reason, LocalDateTime now) {
    this.disabledAt = now;
    this.disabledReason = reason;
    this.updatedAt = now;
  }

  public void unlockAccount(LocalDateTime now) {
    this.disabledAt = null;
    this.disabledReason = null;
    this.updatedAt = now;
  }

  public boolean isEmailVerified() {
    return emailVerified;
  }

  public LocalDateTime getCreatedAt() {
    return createdAt;
  }

  public LocalDateTime getUpdatedAt() {
    return updatedAt;
  }

  public String getPasswordHash() {
    return passwordHash;
  }

  public int getFailedLoginAttempts() {
    return failedLoginAttempts;
  }

  public LocalDateTime getLockedUntil() {
    return lockedUntil;
  }

  public boolean isTemporarilyLocked(LocalDateTime now) {
    return lockedUntil != null
        && lockedUntil.isAfter(now);
  }

  public void recordFailedLogin(LocalDateTime now) {

    int attempts = failedLoginAttempts + 1;

    if (attempts >= 5) {
      failedLoginAttempts = 0;
      lockedUntil = now.plusMinutes(15);
    } else {
      failedLoginAttempts = attempts;
    }

    updatedAt = now;
  }

  public void recordSuccessfulLogin(LocalDateTime now) {
    failedLoginAttempts = 0;
    lockedUntil = null;
    lastActiveAt = now;
    updatedAt = now;
  }

  public void recordSessionActivity(LocalDateTime now) {
    this.lastActiveAt = now;
    this.updatedAt = now;
  }

}