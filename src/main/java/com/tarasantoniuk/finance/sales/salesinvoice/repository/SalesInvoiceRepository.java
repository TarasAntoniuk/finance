package com.tarasantoniuk.finance.sales.salesinvoice.repository;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.sales.salesinvoice.entity.SalesInvoice;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SalesInvoiceRepository extends JpaRepository<SalesInvoice, Long> {

    @Query("""
            SELECT DISTINCT i FROM SalesInvoice i
            JOIN FETCH i.organization
            JOIN FETCH i.customer
            JOIN FETCH i.contract
            JOIN FETCH i.currency
            LEFT JOIN FETCH i.warehouse
            LEFT JOIN FETCH i.lines l
            LEFT JOIN FETCH l.item
            WHERE i.id = :id
            """)
    Optional<SalesInvoice> findByIdWithDetails(@Param("id") Long id);

    /**
     * Row lock held until the transaction ends; serialises edits and status changes of one invoice.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM SalesInvoice i WHERE i.id = :id")
    Optional<SalesInvoice> findByIdForUpdate(@Param("id") Long id);

    @Query(value = """
            SELECT i FROM SalesInvoice i
            JOIN FETCH i.organization
            JOIN FETCH i.customer
            JOIN FETCH i.contract
            JOIN FETCH i.currency
            WHERE (:organizationId IS NULL OR i.organization.id = :organizationId)
              AND (:customerId IS NULL OR i.customer.id = :customerId)
              AND (:status IS NULL OR i.status = :status)
            """,
            countQuery = """
            SELECT COUNT(i) FROM SalesInvoice i
            WHERE (:organizationId IS NULL OR i.organization.id = :organizationId)
              AND (:customerId IS NULL OR i.customer.id = :customerId)
              AND (:status IS NULL OR i.status = :status)
            """)
    Page<SalesInvoice> search(@Param("organizationId") Long organizationId,
                                 @Param("customerId") Long customerId,
                                 @Param("status") DocumentStatus status,
                                 Pageable pageable);
}
