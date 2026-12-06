package com.lexi.admin.repository;

import com.lexi.admin.domain.AuditAction;
import com.lexi.admin.domain.AuditLog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface AuditLogRepository
    extends JpaRepository<AuditLog, String>,
    JpaSpecificationExecutor<AuditLog> {

  List<AuditLog> findAllByActionOrderByCreatedAtDesc(AuditAction action);

  List<AuditLog> findAllByAdminEmailOrderByCreatedAtDesc(String adminEmail);

  @Query("SELECT DISTINCT a.adminEmail FROM AuditLog a ORDER BY a.adminEmail ASC")
  List<String> findDistinctAdminEmails();
}
