package com.bayport.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Single-row sequence for permanent Unique Pet IDs (BVC-PET-000001).
 * Advanced only via {@link com.bayport.service.PetCodeService} under a pessimistic lock.
 */
@Entity
@Table(name = "pet_code_sequence")
public class PetCodeSequence {

    @Id
    private Integer id = 1;

    @Column(name = "next_value", nullable = false)
    private long nextValue = 1L;

    public Integer getId() {
        return id;
    }

    public void setId(Integer id) {
        this.id = id;
    }

    public long getNextValue() {
        return nextValue;
    }

    public void setNextValue(long nextValue) {
        this.nextValue = nextValue;
    }
}
