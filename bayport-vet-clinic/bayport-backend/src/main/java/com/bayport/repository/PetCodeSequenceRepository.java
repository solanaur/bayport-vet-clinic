package com.bayport.repository;

import com.bayport.entity.PetCodeSequence;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PetCodeSequenceRepository extends JpaRepository<PetCodeSequence, Integer> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from PetCodeSequence s where s.id = 1")
    Optional<PetCodeSequence> findForUpdate();
}
