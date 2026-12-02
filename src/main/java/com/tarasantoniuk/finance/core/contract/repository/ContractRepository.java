package com.tarasantoniuk.finance.core.contract.repository;

import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ContractRepository extends JpaRepository<Contract, Long> {

    @Query("""
            SELECT c FROM Contract c
            JOIN FETCH c.organization
            JOIN FETCH c.counterparty
            LEFT JOIN FETCH c.currency
            WHERE c.id = :id
            """)
    Optional<Contract> findByIdWithDetails(@Param("id") Long id);

    @Query("""
            SELECT COUNT(c) > 0 FROM Contract c
            WHERE c.organization.id = :organizationId AND c.counterparty.id = :counterpartyId
              AND c.number = :number AND (:excludedId IS NULL OR c.id <> :excludedId)
            """)
    boolean existsNumber(@Param("organizationId") Long organizationId,
                         @Param("counterpartyId") Long counterpartyId,
                         @Param("number") String number,
                         @Param("excludedId") Long excludedId);

    @Query(value = """
            SELECT c FROM Contract c
            JOIN FETCH c.organization
            JOIN FETCH c.counterparty
            LEFT JOIN FETCH c.currency
            WHERE (:organizationId IS NULL OR c.organization.id = :organizationId)
              AND (:counterpartyId IS NULL OR c.counterparty.id = :counterpartyId)
              AND (:type IS NULL OR c.type = :type)
              AND (:activeOnly = false OR c.isActive = true)
            """,
            countQuery = """
            SELECT COUNT(c) FROM Contract c
            WHERE (:organizationId IS NULL OR c.organization.id = :organizationId)
              AND (:counterpartyId IS NULL OR c.counterparty.id = :counterpartyId)
              AND (:type IS NULL OR c.type = :type)
              AND (:activeOnly = false OR c.isActive = true)
            """)
    Page<Contract> search(@Param("organizationId") Long organizationId,
                          @Param("counterpartyId") Long counterpartyId,
                          @Param("type") ContractType type,
                          @Param("activeOnly") boolean activeOnly,
                          Pageable pageable);
}
