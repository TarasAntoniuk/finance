package com.tarasantoniuk.finance.banking.bankreceipt.entity;

import com.tarasantoniuk.finance.banking.bankreceipt.enums.ReceiptType;
import com.tarasantoniuk.finance.banking.common.entity.MonetaryDocument;
import com.tarasantoniuk.finance.banking.common.enums.TransactionType;
import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Bank Receipt - document representing money received into bank account.
 * <p>
 * Examples:
 * - Customer payment for goods/services
 * - Loan received from bank
 * - Refund from supplier
 * - Interest income
 * <p>
 * When posted, creates INBOUND transaction event(s).
 */
@Entity
@Table(name = "bank_receipts", indexes = {
        @Index(name = "idx_bank_receipt_account", columnList = "account_id"),
        @Index(name = "idx_bank_receipt_counterparty", columnList = "counterparty_id"),
        @Index(name = "idx_bank_receipt_external_id", columnList = "externalTransactionId"),
        @Index(name = "idx_bank_receipt_status", columnList = "status"),
        @Index(name = "idx_bank_receipt_transaction_dt", columnList = "transaction_date_time")
})
public class BankReceipt extends MonetaryDocument {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "bank_receipt_seq")
    @SequenceGenerator(
            name = "bank_receipt_seq",
            sequenceName = "bank_receipt_id_seq",
            allocationSize = 50
    )
    private Long id;

    /**
     * Type of receipt transaction
     */
    @Column(nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    private ReceiptType receiptType;

    /**
     * Incoming document number from counterparty (invoice, contract, etc.)
     */
    @Column(length = 100)
    private String incomingDocumentNumber;

    /**
     * Explicit sales invoice allocations of a customer payment. Empty means: settle the customer's unpaid
     * invoices oldest due date first.
     */
    @ElementCollection
    @CollectionTable(name = "bank_receipt_allocations", joinColumns = @JoinColumn(name = "receipt_id"))
    @BatchSize(size = 50)
    private List<BankReceiptAllocation> allocations = new ArrayList<>();

    // Getters and Setters

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public List<BankReceiptAllocation> getAllocations() {
        return Collections.unmodifiableList(allocations);
    }

    public void replaceAllocations(List<BankReceiptAllocation> newAllocations) {
        allocations.clear();
        allocations.addAll(newAllocations);
    }

    public ReceiptType getReceiptType() {
        return receiptType;
    }

    public void setReceiptType(ReceiptType receiptType) {
        this.receiptType = receiptType;
    }

    public String getIncomingDocumentNumber() {
        return incomingDocumentNumber;
    }

    public void setIncomingDocumentNumber(String incomingDocumentNumber) {
        this.incomingDocumentNumber = incomingDocumentNumber;
    }

    @Override
    public TransactionType getTransactionType() {
        return TransactionType.INBOUND;
    }
}