package com.bayport.repository;

import com.bayport.entity.LoginLockout;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface LoginLockoutRepository extends JpaRepository<LoginLockout, Long> {
    Optional<LoginLockout> findByLockKey(String lockKey);
    void deleteByLockKey(String lockKey);

    @Modifying
    @Query("delete from LoginLockout l where l.lockedUntilEpoch > 0 and l.lockedUntilEpoch < :cutoff and l.nextAllowedEpoch < :cutoff")
    int deleteExpiredLocks(@Param("cutoff") long cutoff);
}
