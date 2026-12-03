package com.tarasantoniuk.finance.banking.bankreceipt.service;

import com.tarasantoniuk.finance.banking.bankaccount.entity.BankAccount;
import com.tarasantoniuk.finance.banking.bankaccount.repository.BankAccountRepository;
import com.tarasantoniuk.finance.banking.bankaccountbalance.service.BankAccountBalanceService;
import com.tarasantoniuk.finance.banking.bankaccounttransaction.service.BankAccountTransactionService;
import com.tarasantoniuk.finance.banking.bankreceipt.dto.BankReceiptRequestDto;
import com.tarasantoniuk.finance.banking.bankreceipt.dto.BankReceiptResponseDto;
import com.tarasantoniuk.finance.banking.bankreceipt.dto.SalesInvoiceAllocationDto;
import com.tarasantoniuk.finance.banking.bankreceipt.entity.BankReceipt;
import com.tarasantoniuk.finance.banking.bankreceipt.entity.BankReceiptAllocation;
import com.tarasantoniuk.finance.banking.bankreceipt.enums.ReceiptType;
import com.tarasantoniuk.finance.banking.bankreceipt.mapper.BankReceiptMapper;
import com.tarasantoniuk.finance.banking.bankreceipt.repository.BankReceiptRepository;
import com.tarasantoniuk.finance.banking.common.validation.InvoiceAllocationRules;
import com.tarasantoniuk.finance.banking.common.validation.SettlementContractRule;
import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.common.document.exception.InvalidDocumentStatusException;
import com.tarasantoniuk.finance.common.dto.PageMetadata;
import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.common.exception.ResourceAlreadyExistsException;
import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.contract.service.ContractService;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.counterparty.repository.CounterpartyRepository;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.currency.repository.CurrencyRepository;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import com.tarasantoniuk.finance.settlement.model.DocumentRef;
import com.tarasantoniuk.finance.settlement.model.PaymentAllocation;
import com.tarasantoniuk.finance.settlement.model.SettlementDocumentTypes;
import com.tarasantoniuk.finance.settlement.model.SettlementKey;
import com.tarasantoniuk.finance.settlement.service.SettlementService;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class BankReceiptService {


    private final BankReceiptRepository bankReceiptRepository;
    private final BankReceiptMapper bankReceiptMapper;
    private final BankAccountRepository bankAccountRepository;
    private final CounterpartyRepository counterpartyRepository;
    private final CurrencyRepository currencyRepository;
    private final OrganizationRepository organizationRepository;
    private final BankAccountTransactionService transactionService;
    private final BankAccountBalanceService balanceService;
    private final OrganizationSecurityContext orgContext;
    private final SettlementService settlementService;
    private final ContractService contractService;

    public BankReceiptService(
            BankReceiptRepository bankReceiptRepository,
            BankReceiptMapper bankReceiptMapper,
            BankAccountRepository bankAccountRepository,
            CounterpartyRepository counterpartyRepository,
            CurrencyRepository currencyRepository,
            OrganizationRepository organizationRepository,
            BankAccountTransactionService transactionService,
            BankAccountBalanceService balanceService,
            OrganizationSecurityContext orgContext,
            SettlementService settlementService,
            ContractService contractService) {
        this.bankReceiptRepository = bankReceiptRepository;
        this.bankReceiptMapper = bankReceiptMapper;
        this.bankAccountRepository = bankAccountRepository;
        this.counterpartyRepository = counterpartyRepository;
        this.currencyRepository = currencyRepository;
        this.organizationRepository = organizationRepository;
        this.transactionService = transactionService;
        this.balanceService = balanceService;
        this.orgContext = orgContext;
        this.settlementService = settlementService;
        this.contractService = contractService;
    }

    /**
     * Returns the organizationId to apply as a query filter.
     * Admin sees all orgs (null = bypass filter); non-admin is scoped to their own org.
     */
    private Long queryOrgScope() {
        return orgContext.isAdmin() ? null : orgContext.getActiveOrganizationId();
    }

    /**
     * Create new bank receipt in DRAFT status
     */
    public BankReceiptResponseDto create(BankReceiptRequestDto requestDto) {
        requestDto.setOrganizationId(orgContext.resolveOrganizationId(requestDto.getOrganizationId()));

        // Check for duplicate external transaction ID
        if (requestDto.getExternalTransactionId() != null &&
                bankReceiptRepository.existsByExternalTransactionId(requestDto.getExternalTransactionId())) {
            throw new ResourceAlreadyExistsException(
                    "Bank receipt with external transaction ID already exists: " +
                            requestDto.getExternalTransactionId()
            );
        }

        // Map DTO to entity
        BankReceipt receipt = bankReceiptMapper.toEntity(requestDto);

        // Load related entities
        loadRelatedEntities(receipt, requestDto);

        // Set default status
        receipt.setStatus(DocumentStatus.DRAFT);

        // Save
        BankReceipt savedReceipt = bankReceiptRepository.save(receipt);

        // Map to response DTO
        return bankReceiptMapper.toResponseDto(savedReceipt);
    }

    /**
     * Update existing bank receipt (only if in DRAFT status)
     */
    public BankReceiptResponseDto update(Long id, BankReceiptRequestDto requestDto) {
        BankReceipt existing = findEntityByIdOrThrow(id);
        requestDto.setOrganizationId(orgContext.resolveOrganizationId(requestDto.getOrganizationId()));

        // Only DRAFT documents can be modified
        if (!existing.isMutable()) {
            throw new InvalidDocumentStatusException(
                    "Cannot update receipt in status " + existing.getStatus()
            );
        }

        // Update entity from DTO
        bankReceiptMapper.updateEntityFromDto(requestDto, existing);

        // Reload related entities
        loadRelatedEntities(existing, requestDto);

        // Save
        BankReceipt updatedReceipt = bankReceiptRepository.save(existing);

        // Map to response DTO
        return bankReceiptMapper.toResponseDto(updatedReceipt);
    }

    /**
     * Find receipt by ID
     */
    @Transactional(readOnly = true)
    public BankReceiptResponseDto findById(Long id) {
        BankReceipt receipt = findEntityByIdOrThrow(id);
        return bankReceiptMapper.toResponseDto(receipt);
    }

    /**
     * Find all receipts with pagination
     */
    @Transactional(readOnly = true)
    public PageResponse<BankReceiptResponseDto> findAll(Pageable pageable) {
        Page<BankReceipt> receiptsPage = bankReceiptRepository.findAllWithDetails(queryOrgScope(), pageable);
        List<BankReceiptResponseDto> dtoList = receiptsPage.map(bankReceiptMapper::toResponseDto).getContent();
        return buildPageResponse(receiptsPage, dtoList);
    }

    /**
     * Find receipts by account
     */
    @Transactional(readOnly = true)
    public PageResponse<BankReceiptResponseDto> findByAccountId(Long accountId, Pageable pageable) {
        Page<BankReceipt> receiptsPage = bankReceiptRepository.findByAccountId(accountId, queryOrgScope(), pageable);
        List<BankReceiptResponseDto> dtoList = receiptsPage.map(bankReceiptMapper::toResponseDto).getContent();
        return buildPageResponse(receiptsPage, dtoList);
    }

    /**
     * Find receipts by counterparty
     */
    @Transactional(readOnly = true)
    public PageResponse<BankReceiptResponseDto> findByCounterpartyId(Long counterpartyId, Pageable pageable) {
        Page<BankReceipt> receiptsPage = bankReceiptRepository.findByCounterpartyId(counterpartyId, queryOrgScope(), pageable);
        List<BankReceiptResponseDto> dtoList = receiptsPage.map(bankReceiptMapper::toResponseDto).getContent();
        return buildPageResponse(receiptsPage, dtoList);
    }

    /**
     * Find receipts by status
     */
    @Transactional(readOnly = true)
    public PageResponse<BankReceiptResponseDto> findByStatus(DocumentStatus status, Pageable pageable) {
        Page<BankReceipt> receiptsPage = bankReceiptRepository.findByStatus(status, queryOrgScope(), pageable);
        List<BankReceiptResponseDto> dtoList = receiptsPage.map(bankReceiptMapper::toResponseDto).getContent();
        return buildPageResponse(receiptsPage, dtoList);
    }

    /**
     * Find receipts by datetime range
     */
    @Transactional(readOnly = true)
    public PageResponse<BankReceiptResponseDto> findByDateTimeRange(
            LocalDateTime startDateTime,
            LocalDateTime endDateTime,
            Pageable pageable) {
        Page<BankReceipt> receiptsPage = bankReceiptRepository.findByTransactionDateTimeBetween(
                startDateTime, endDateTime, queryOrgScope(), pageable);
        List<BankReceiptResponseDto> dtoList = receiptsPage.map(bankReceiptMapper::toResponseDto).getContent();
        return buildPageResponse(receiptsPage, dtoList);
    }

    /**
     * Delete receipt (only if in DRAFT status)
     */
    public void delete(Long id) {
        BankReceipt receipt = findEntityByIdOrThrow(id);

        // Only DRAFT documents can be deleted
        if (!receipt.isMutable()) {
            throw new InvalidDocumentStatusException(
                    "Cannot delete receipt in status " + receipt.getStatus()
            );
        }

        bankReceiptRepository.delete(receipt);
    }

    /**
     * Post bank receipt - create transaction event in Event Sourcing
     */
    public BankReceiptResponseDto post(Long id) {
        BankReceipt receipt = findEntityForStatusChange(id);

        // Only DRAFT documents can be posted
        if (receipt.getStatus() != DocumentStatus.DRAFT) {
            throw new InvalidDocumentStatusException(
                    "Cannot post receipt in status " + receipt.getStatus()
            );
        }

        SettlementContractRule.requireContract(receipt.getReceiptType().settlementContractType(), receipt.getContract());

        // Use unified method to post document
        transactionService.postDocument(
                receipt.getAccount().getId(),
                receipt.getOrganization().getId(),
                receipt.getCurrency().getId(),
                receipt.getTransactionDateTime(),
                receipt.getAmount(),
                receipt.getDescription(),
                SettlementDocumentTypes.BANK_RECEIPT,
                receipt.getId()
        );

        // A supplier refund above the unused prepayments is refused with 409
        if (receipt.getReceiptType() == ReceiptType.SUPPLIER_REFUND) {
            settlementService.postRefund(settlementKey(receipt), settlementRef(receipt),
                    receipt.getTransactionDateTime(), receipt.getAmount());
        } else if (receipt.getReceiptType().writesSettlements()) {
            settlementService.postPayment(settlementKey(receipt), settlementRef(receipt),
                    receipt.getTransactionDateTime(), receipt.getAmount(), settlementAllocations(receipt));
        }

        // Update document status
        receipt.setStatus(DocumentStatus.POSTED);
        BankReceipt postedReceipt = bankReceiptRepository.save(receipt);

        return bankReceiptMapper.toResponseDto(postedReceipt);
    }

    /**
     * Unpost bank receipt - reverse transaction event
     */
    public BankReceiptResponseDto unpost(Long id) {
        BankReceipt receipt = findEntityForStatusChange(id);

        // Only POSTED documents can be unposted
        if (receipt.getStatus() != DocumentStatus.POSTED) {
            throw new InvalidDocumentStatusException(
                    "Cannot unpost receipt in status " + receipt.getStatus()
            );
        }

        bankAccountRepository.findByIdForUpdate(receipt.getAccount().getId());

        // Use unified method to reverse document
        transactionService.reverseDocument(
                SettlementDocumentTypes.BANK_RECEIPT,
                receipt.getId(),
                receipt.getDescription()
        );

        settlementService.reverse(settlementRef(receipt));

        // Removing money received in the past must not make any later balance negative
        balanceService.ensureBalanceNonNegativeFrom(receipt.getAccount().getId(), receipt.getTransactionDateTime());

        // Update document status
        receipt.setStatus(DocumentStatus.DRAFT);
        BankReceipt unpostedReceipt = bankReceiptRepository.save(receipt);

        return bankReceiptMapper.toResponseDto(unpostedReceipt);
    }

    // ========== PRIVATE HELPER METHODS ==========

    /**
     * Locks the receipt row before reading it, so concurrent post/unpost requests for the same
     * document run one after another and the second one sees the status set by the first.
     */
    private BankReceipt findEntityForStatusChange(Long id) {
        bankReceiptRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Bank receipt not found with id: " + id
                ));
        return findEntityByIdOrThrow(id);
    }

    private BankReceipt findEntityByIdOrThrow(Long id) {
        BankReceipt receipt = bankReceiptRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Bank receipt not found with id: " + id
                ));
        orgContext.validateAccess(receipt.getOrganization().getId());
        return receipt;
    }

    private void loadRelatedEntities(BankReceipt receipt, BankReceiptRequestDto requestDto) {
        // Load account
        BankAccount account = bankAccountRepository.findById(requestDto.getAccountId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Bank account not found with id: " + requestDto.getAccountId()
                ));
        receipt.setAccount(account);

        // Load counterparty
        Counterparty counterparty = counterpartyRepository.findById(requestDto.getCounterpartyId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Counterparty not found with id: " + requestDto.getCounterpartyId()
                ));
        receipt.setCounterparty(counterparty);

        // Load counterparty bank account (optional)
        if (requestDto.getCounterpartyBankAccountId() != null) {
            BankAccount counterpartyAccount = bankAccountRepository
                    .findById(requestDto.getCounterpartyBankAccountId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Counterparty bank account not found with id: " +
                                    requestDto.getCounterpartyBankAccountId()
                    ));
            receipt.setCounterpartyBankAccount(counterpartyAccount);
        } else {
            receipt.setCounterpartyBankAccount(null);
        }

        // Load currency
        Currency currency = currencyRepository.findById(requestDto.getCurrencyId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Currency not found with id: " + requestDto.getCurrencyId()
                ));
        receipt.setCurrency(currency);

        // Load organization
        Organization organization = organizationRepository.findById(requestDto.getOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Organization not found with id: " + requestDto.getOrganizationId()
                ));
        receipt.setOrganization(organization);

        ReceiptType type = requestDto.getReceiptType();
        receipt.setContract(contractService.resolveForSettlement(type.writesSettlements(),
                requestDto.getContractId(), organization.getId(), requestDto.getCounterpartyId(),
                type.settlementContractType(), requestDto.getCurrencyId()));
        receipt.replaceAllocations(toAllocations(requestDto));
    }

    /**
     * Explicit invoice allocations are allowed only on customer payments.
     */
    private static List<BankReceiptAllocation> toAllocations(BankReceiptRequestDto requestDto) {
        List<SalesInvoiceAllocationDto> requested = requestDto.getAllocations();
        if (requested.isEmpty()) {
            return List.of();
        }
        if (requestDto.getReceiptType() != ReceiptType.CUSTOMER_PAYMENT) {
            throw new ValidationException("Invoice allocations are only allowed on customer payments, not "
                    + requestDto.getReceiptType());
        }
        InvoiceAllocationRules.validate(requested, SalesInvoiceAllocationDto::salesInvoiceId,
                SalesInvoiceAllocationDto::amount, requestDto.getAmount(), "sales invoice", "receipt");
        return requested.stream()
                .map(allocation -> new BankReceiptAllocation(allocation.salesInvoiceId(), allocation.amount()))
                .toList();
    }

    private static List<PaymentAllocation> settlementAllocations(BankReceipt receipt) {
        return receipt.getAllocations().stream()
                .map(allocation -> new PaymentAllocation(
                        new DocumentRef(SettlementDocumentTypes.SALES_INVOICE, allocation.getSalesInvoiceId()),
                        allocation.getAmount()))
                .toList();
    }

    private static SettlementKey settlementKey(BankReceipt receipt) {
        return new SettlementKey(receipt.getOrganization().getId(), receipt.getCounterparty().getId(),
                receipt.getContract().getId(), receipt.getCurrency().getId());
    }

    private static DocumentRef settlementRef(BankReceipt receipt) {
        return new DocumentRef(SettlementDocumentTypes.BANK_RECEIPT, receipt.getId());
    }

    private <T> PageResponse<T> buildPageResponse(Page<?> page, List<T> content) {
        PageMetadata metadata = PageMetadata.builder()
                .currentPage(page.getNumber())
                .totalPages(page.getTotalPages())
                .pageSize(page.getSize())
                .totalElements(page.getTotalElements())
                .hasNext(page.hasNext())
                .hasPrevious(page.hasPrevious())
                .build();

        return PageResponse.<T>builder()
                .content(content)
                .metadata(metadata)
                .build();
    }
}