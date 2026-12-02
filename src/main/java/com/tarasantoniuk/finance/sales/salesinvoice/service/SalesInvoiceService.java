package com.tarasantoniuk.finance.sales.salesinvoice.service;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.common.document.exception.InvalidDocumentStatusException;
import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import com.tarasantoniuk.finance.core.contract.service.ContractService;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.counterparty.repository.CounterpartyRepository;
import com.tarasantoniuk.finance.core.currency.repository.CurrencyRepository;
import com.tarasantoniuk.finance.core.invoice.service.InvoiceLineFactory;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceRequest;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceResponse;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceSummary;
import com.tarasantoniuk.finance.sales.salesinvoice.entity.SalesInvoice;
import com.tarasantoniuk.finance.sales.salesinvoice.entity.SalesInvoiceLine;
import com.tarasantoniuk.finance.sales.salesinvoice.exception.SalesInvoiceNotFoundException;
import com.tarasantoniuk.finance.sales.salesinvoice.mapper.SalesInvoiceMapper;
import com.tarasantoniuk.finance.sales.salesinvoice.repository.SalesInvoiceRepository;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import com.tarasantoniuk.finance.settlement.model.DocumentRef;
import com.tarasantoniuk.finance.settlement.model.SettlementKey;
import com.tarasantoniuk.finance.settlement.service.SettlementService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Sales invoices: DRAFT documents are edited freely. The first posting assigns the number; posting opens
 * the customer's debt in counterparty settlements and consumes the customer's unused advances, unposting
 * reverses it and keeps the number. Every status change and edit locks the invoice row.
 */
@Service
@Transactional
public class SalesInvoiceService {

    private final SalesInvoiceRepository invoiceRepository;
    private final CounterpartyRepository counterpartyRepository;
    private final CurrencyRepository currencyRepository;
    private final OrganizationRepository organizationRepository;
    private final InvoiceLineFactory lineFactory;
    private final SalesInvoiceNumberGenerator numberGenerator;
    private final SettlementService settlementService;
    private final ContractService contractService;
    private final OrganizationSecurityContext orgContext;
    private final SalesInvoiceMapper mapper;

    public SalesInvoiceService(SalesInvoiceRepository invoiceRepository,
                               CounterpartyRepository counterpartyRepository,
                               CurrencyRepository currencyRepository,
                               OrganizationRepository organizationRepository,
                               InvoiceLineFactory lineFactory,
                               SalesInvoiceNumberGenerator numberGenerator,
                               SettlementService settlementService,
                               ContractService contractService,
                               OrganizationSecurityContext orgContext,
                               SalesInvoiceMapper mapper) {
        this.invoiceRepository = invoiceRepository;
        this.counterpartyRepository = counterpartyRepository;
        this.currencyRepository = currencyRepository;
        this.organizationRepository = organizationRepository;
        this.lineFactory = lineFactory;
        this.numberGenerator = numberGenerator;
        this.settlementService = settlementService;
        this.contractService = contractService;
        this.orgContext = orgContext;
        this.mapper = mapper;
    }

    public SalesInvoiceResponse create(SalesInvoiceRequest request) {
        Long organizationId = orgContext.resolveOrganizationId(request.organizationId());
        SalesInvoice invoice = new SalesInvoice();
        invoice.setOrganization(organizationRepository.getReferenceById(organizationId));
        apply(request, invoice, organizationId);
        return mapper.toResponse(invoiceRepository.save(invoice));
    }

    public SalesInvoiceResponse update(Long id, SalesInvoiceRequest request) {
        SalesInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "update");
        apply(request, invoice, invoice.getOrganization().getId());
        return mapper.toResponse(invoiceRepository.save(invoice));
    }

    /**
     * Only drafts that never received a number: deleting a numbered invoice would leave a gap.
     */
    public void delete(Long id) {
        SalesInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "delete");
        if (invoice.hasNumber()) {
            throw new InvalidDocumentStatusException("Sales invoice " + invoice.getNumber()
                    + " has an issued number and cannot be deleted; correct it and post it again");
        }
        invoiceRepository.delete(invoice);
    }

    @Transactional(readOnly = true)
    public SalesInvoiceResponse getById(Long id) {
        return mapper.toResponse(findWithDetails(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<SalesInvoiceSummary> search(Long customerId, DocumentStatus status, int page, int size) {
        Long organizationScope = orgContext.isAdmin() ? null : orgContext.getActiveOrganizationId();
        Page<SalesInvoice> invoices = invoiceRepository.search(organizationScope, customerId, status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "issueDate", "id")));
        return PageResponse.of(invoices, invoices.map(mapper::toSummary).getContent());
    }

    public SalesInvoiceResponse post(Long id) {
        SalesInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "post");
        if (invoice.getTotalGross().signum() <= 0) {
            throw new ValidationException("Invoice total must be positive to post");
        }
        if (!invoice.hasNumber()) {
            invoice.setNumber(numberGenerator.next(invoice.getOrganization().getId(),
                    invoice.getIssueDate().getYear()));
        }

        settlementService.postInvoice(settlementKey(invoice), documentRef(invoice),
                invoice.getTransactionDateTime(), invoice.getDueDate(), invoice.getTotalGross());

        invoice.setStatus(DocumentStatus.POSTED);
        invoice.setPostedAt(LocalDateTime.now());
        return mapper.toResponse(invoiceRepository.save(invoice));
    }

    /**
     * Refused with 409 by settlements while customer receipts are allocated to the invoice.
     */
    public SalesInvoiceResponse unpost(Long id) {
        SalesInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.POSTED, "unpost");

        settlementService.reverse(documentRef(invoice));

        invoice.setStatus(DocumentStatus.DRAFT);
        invoice.setPostedAt(null);
        return mapper.toResponse(invoiceRepository.save(invoice));
    }

    private void apply(SalesInvoiceRequest request, SalesInvoice invoice, Long organizationId) {
        if (request.dueDate() != null && request.dueDate().isBefore(request.issueDate())) {
            throw new ValidationException("Due date " + request.dueDate()
                    + " is before the issue date " + request.issueDate());
        }

        invoice.setCustomer(findCustomer(request.customerId()));
        invoice.setCurrency(currencyRepository.findById(request.currencyId())
                .orElseThrow(() -> new ResourceNotFoundException("Currency", "id", request.currencyId())));
        invoice.setContract(contractService.requireUsable(request.contractId(), organizationId,
                request.customerId(), ContractType.CUSTOMER, request.currencyId()));
        invoice.setIssueDate(request.issueDate());
        invoice.setDueDate(request.dueDate());
        invoice.setTransactionDateTime(request.postingDateTime() != null
                ? request.postingDateTime()
                : request.issueDate().atStartOfDay());
        invoice.setBuyerReference(request.buyerReference());
        invoice.setDescription(request.note());
        invoice.replaceLines(lineFactory.build(request.lines(), SalesInvoiceLine::new));
    }

    private Counterparty findCustomer(Long customerId) {
        Counterparty customer = counterpartyRepository.findById(customerId)
                .orElseThrow(() -> new ResourceNotFoundException("Counterparty", "id", customerId));
        if (customer.getType() == Counterparty.CounterpartyType.SUPPLIER) {
            throw new ValidationException("Counterparty " + customer.getCode() + " is a supplier, not a customer");
        }
        if (!Boolean.TRUE.equals(customer.getIsActive())) {
            throw new ValidationException("Counterparty " + customer.getCode() + " is inactive");
        }
        return customer;
    }

    private SalesInvoice findForChange(Long id) {
        invoiceRepository.findByIdForUpdate(id).orElseThrow(() -> new SalesInvoiceNotFoundException(id));
        return findWithDetails(id);
    }

    private SalesInvoice findWithDetails(Long id) {
        SalesInvoice invoice = invoiceRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new SalesInvoiceNotFoundException(id));
        orgContext.validateAccess(invoice.getOrganization().getId());
        return invoice;
    }

    private static void requireStatus(SalesInvoice invoice, DocumentStatus expected, String operation) {
        if (invoice.getStatus() != expected) {
            throw new InvalidDocumentStatusException(invoice.getStatus(), expected, operation);
        }
    }

    private static SettlementKey settlementKey(SalesInvoice invoice) {
        return new SettlementKey(invoice.getOrganization().getId(), invoice.getCustomer().getId(),
                invoice.getContract().getId(), invoice.getCurrency().getId());
    }

    private static DocumentRef documentRef(SalesInvoice invoice) {
        return new DocumentRef(SalesInvoice.DOCUMENT_TYPE, invoice.getId());
    }
}
