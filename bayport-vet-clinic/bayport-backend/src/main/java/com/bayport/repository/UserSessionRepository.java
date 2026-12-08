package com.bayport.repository;

import com.bayport.entity.UserSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface UserSessionRepository extends JpaRepository<UserSession, Long> {

    Optional<UserSession> findBySessionKey(String sessionKey);

    @Query("""
            select s from UserSession s
            join fetch s.user u
            where s.revokedAt is null
            order by s.lastSeenAt desc
            """)
    List<UserSession> findActiveWithUser();

    List<UserSession> findByUserIdAndRevokedAtIsNullOrderByLastSeenAtDesc(Long userId);

    void deleteByUserId(Long userId);
}
