package com.lexi.notification.repository;

import com.lexi.notification.domain.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface NotificationRepository
    extends JpaRepository<Notification, String> {

  Page<Notification> findAllByUser_IdOrderBySentAtDescIdDesc(String userId, Pageable pageable);

  long countByUser_IdAndReadFalse(String userId);

  Optional<Notification> findByIdAndUser_Id(String id, String userId);

  @Modifying(clearAutomatically = true, flushAutomatically = true)
  @Query("""
      UPDATE Notification n
      SET n.read = true
      WHERE n.user.id = :userId
        AND n.read = false
      """)
  int markAllReadByUserId(@Param("userId") String userId);
}
