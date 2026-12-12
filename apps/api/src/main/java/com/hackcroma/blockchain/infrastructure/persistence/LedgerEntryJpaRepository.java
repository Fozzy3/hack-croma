package com.hackcroma.blockchain.infrastructure.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface LedgerEntryJpaRepository extends JpaRepository<LedgerEntryEntity, Long> {

    /** El número es arbitrario: identifica el candado de la cadena. */
    @Query(value = "SELECT 1 FROM pg_advisory_xact_lock(20260810)", nativeQuery = true)
    int lockChain();

    List<LedgerEntryEntity> findByHashIsNotNullOrderByIdAsc();

    Optional<LedgerEntryEntity> findFirstByHashIsNotNullOrderByIdDesc();
}
