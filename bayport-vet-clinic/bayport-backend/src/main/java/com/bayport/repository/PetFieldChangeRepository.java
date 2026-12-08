package com.bayport.repository;

import com.bayport.entity.PetFieldChange;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PetFieldChangeRepository extends JpaRepository<PetFieldChange, Long> {
    List<PetFieldChange> findByPetIdOrderByChangedAtDescIdDesc(Long petId);
}
