package com.tarasantoniuk.finance.settlement.repository;

import com.tarasantoniuk.finance.settlement.dto.CounterpartyPayable;
import com.tarasantoniuk.finance.settlement.dto.CounterpartyReceivable;
import com.tarasantoniuk.finance.settlement.entity.SettlementOpenItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SettlementOpenItemRepository extends JpaRepository<SettlementOpenItem, Long> {

    Optional<SettlementOpenItem> findBySettlementDocumentTypeAndSettlementDocumentId(String type, Long id);

    /**
     * Unpaid invoices of one key, oldest due date first (no due date last): the FIFO order in which
     * payments are allocated. {@code sign} turns stored amounts into debt (see {@code SettlementDirection}).
     */
    @Query("""
            SELECT o FROM SettlementOpenItem o
            WHERE o.organization.id = :organizationId AND o.counterparty.id = :counterpartyId
              AND o.contract.id = :contractId AND o.currency.id = :currencyId AND o.openAmount * :sign > 0
            ORDER BY o.dueDate ASC NULLS LAST, o.documentDate ASC, o.id ASC
            """)
    List<SettlementOpenItem> findUnpaid(@Param("organizationId") Long organizationId,
                                                 @Param("counterpartyId") Long counterpartyId,
                                                 @Param("contractId") Long contractId,
                                                 @Param("currencyId") Long currencyId,
                                                 @Param("sign") BigDecimal sign);

    /**
     * Unused prepayments (advances) of one key, oldest first. {@code sign} as in {@link #findUnpaid}.
     */
    @Query("""
            SELECT o FROM SettlementOpenItem o
            WHERE o.organization.id = :organizationId AND o.counterparty.id = :counterpartyId
              AND o.contract.id = :contractId AND o.currency.id = :currencyId AND o.openAmount * :sign < 0
            ORDER BY o.documentDate ASC, o.id ASC
            """)
    List<SettlementOpenItem> findPrepayments(@Param("organizationId") Long organizationId,
                                                      @Param("counterpartyId") Long counterpartyId,
                                                      @Param("contractId") Long contractId,
                                                      @Param("currencyId") Long currencyId,
                                                      @Param("sign") BigDecimal sign);

    @Query("""
            SELECT new com.tarasantoniuk.finance.settlement.dto.CounterpartyPayable(
                o.organization.id, o.counterparty.id, o.counterparty.name, o.currency.code,
                SUM(o.openAmount),
                SUM(CASE WHEN o.dueDate < :today THEN o.openAmount ELSE 0 END),
                COUNT(o))
            FROM SettlementOpenItem o
            WHERE (:organizationId IS NULL OR o.organization.id = :organizationId)
              AND o.contract.type = com.tarasantoniuk.finance.core.contract.enums.ContractType.SUPPLIER
            GROUP BY o.organization.id, o.counterparty.id, o.counterparty.name, o.currency.code
            ORDER BY o.counterparty.name, o.currency.code
            """)
    List<CounterpartyPayable> findPayables(@Param("organizationId") Long organizationId,
                                           @Param("today") LocalDate today);

    /**
     * Customer contracts only. Stored amounts are negated, so a positive balance is what customers owe.
     */
    @Query("""
            SELECT new com.tarasantoniuk.finance.settlement.dto.CounterpartyReceivable(
                o.organization.id, o.counterparty.id, o.counterparty.name, o.currency.code,
                -SUM(o.openAmount),
                -SUM(CASE WHEN o.dueDate < :today THEN o.openAmount ELSE 0 END),
                COUNT(o))
            FROM SettlementOpenItem o
            WHERE (:organizationId IS NULL OR o.organization.id = :organizationId)
              AND o.contract.type = com.tarasantoniuk.finance.core.contract.enums.ContractType.CUSTOMER
            GROUP BY o.organization.id, o.counterparty.id, o.counterparty.name, o.currency.code
            ORDER BY o.counterparty.name, o.currency.code
            """)
    List<CounterpartyReceivable> findReceivables(@Param("organizationId") Long organizationId,
                                                 @Param("today") LocalDate today);

    @Query("""
            SELECT o FROM SettlementOpenItem o
            JOIN FETCH o.currency
            JOIN FETCH o.contract
            WHERE o.counterparty.id = :counterpartyId
              AND (:organizationId IS NULL OR o.organization.id = :organizationId)
            ORDER BY o.dueDate ASC NULLS LAST, o.documentDate ASC, o.id ASC
            """)
    List<SettlementOpenItem> findOpenItems(@Param("organizationId") Long organizationId,
                                           @Param("counterpartyId") Long counterpartyId);

    /**
     * Open items for the balance tree, grouped in memory by counterparty, contract and document.
     */
    @Query("""
            SELECT o FROM SettlementOpenItem o
            JOIN FETCH o.counterparty
            JOIN FETCH o.contract
            JOIN FETCH o.currency
            WHERE (:organizationId IS NULL OR o.organization.id = :organizationId)
              AND (:counterpartyId IS NULL OR o.counterparty.id = :counterpartyId)
            ORDER BY o.counterparty.name, o.counterparty.id, o.currency.code, o.contract.number, o.contract.id,
                     o.dueDate ASC NULLS LAST, o.documentDate ASC, o.id ASC
            """)
    List<SettlementOpenItem> findForBalances(@Param("organizationId") Long organizationId,
                                             @Param("counterpartyId") Long counterpartyId);
}
