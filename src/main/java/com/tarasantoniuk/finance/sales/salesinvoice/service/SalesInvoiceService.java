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
import com.tarasantoniuk.finance.inventory.stock.model.StockDocumentRef;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssue;
import com.tarasantoniuk.finance.inventory.stock.model.StockIssueLine;
import com.tarasantoniuk.finance.inventory.stock.model.StockReservation;
import com.tarasantoniuk.finance.inventory.stock.service.StockReservationService;
import com.tarasantoniuk.finance.inventory.stock.service.StockService;
import com.tarasantoniuk.finance.inventory.warehouse.service.WarehouseService;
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

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

/**
 * Sales invoices: DRAFT documents are edited freely. The first posting assigns the number; posting opens
 * the customer's debt in counterparty settlements, consumes the customer's unused advances and issues the
 * goods lines FIFO from the warehouse, using up the draft's reservation. Unposting reverses both and keeps
 * the number. Every status change
 * and edit locks the invoice row.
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
    private final WarehouseService warehouseService;
    private final StockService stockService;
    private final StockReservationService reservationService;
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
                               WarehouseService warehouseService,
                               StockService stockService,
                               StockReservationService reservationService,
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
        this.warehouseService = warehouseService;
        this.stockService = stockService;
        this.reservationService = reservationService;
        this.orgContext = orgContext;
        this.mapper = mapper;
    }

    public SalesInvoiceResponse create(SalesInvoiceRequest request) {
        Long organizationId = orgContext.resolveOrganizationId(request.organizationId());
        SalesInvoice invoice = new SalesInvoice();
        invoice.setOrganization(organizationRepository.getReferenceById(organizationId));
        apply(request, invoice, organizationId);
        return respond(invoiceRepository.save(invoice));
    }

    public SalesInvoiceResponse update(Long id, SalesInvoiceRequest request) {
        SalesInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "update");
        reservationService.release(stockRef(invoice));
        apply(request, invoice, invoice.getOrganization().getId());
        return respond(invoiceRepository.save(invoice));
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
        reservationService.release(stockRef(invoice));
        invoiceRepository.delete(invoice);
    }

    /**
     * Holds the goods lines in the invoice's warehouse until posting; reserving again replaces the
     * previous reservation. Editing or deleting the draft releases it.
     */
    public SalesInvoiceResponse reserve(Long id) {
        SalesInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "reserve");
        List<SalesInvoiceLine> goodsLines = invoice.goodsLines();
        if (goodsLines.isEmpty()) {
            throw new ValidationException("The invoice has no goods lines to reserve");
        }
        reservationService.reserve(new StockReservation(invoice.getOrganization().getId(),
                requireWarehouseId(invoice), stockRef(invoice), stockLines(goodsLines)));
        return respond(invoice);
    }

    public SalesInvoiceResponse release(Long id) {
        SalesInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "release");
        reservationService.release(stockRef(invoice));
        return respond(invoice);
    }

    @Transactional(readOnly = true)
    public SalesInvoiceResponse getById(Long id) {
        return respond(findWithDetails(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<SalesInvoiceSummary> search(Long customerId, DocumentStatus status, int page, int size) {
        Long organizationScope = orgContext.isAdmin() ? null : orgContext.getActiveOrganizationId();
        Page<SalesInvoice> invoices = invoiceRepository.search(organizationScope, customerId, status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "issueDate", "id")));
        Set<Long> reserved = reservationService.findReserved(SalesInvoice.DOCUMENT_TYPE,
                invoices.map(SalesInvoice::getId).getContent());
        return PageResponse.of(invoices, invoices
                .map(invoice -> mapper.toSummary(invoice, reserved.contains(invoice.getId())))
                .getContent());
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
        issueGoods(invoice);

        invoice.setStatus(DocumentStatus.POSTED);
        invoice.setPostedAt(LocalDateTime.now());
        return respond(invoiceRepository.save(invoice));
    }

    /**
     * Refused with 409 by settlements while customer receipts are allocated to the invoice. The goods return
     * to the lots they were taken from.
     */
    public SalesInvoiceResponse unpost(Long id) {
        SalesInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.POSTED, "unpost");

        settlementService.reverse(documentRef(invoice));
        stockService.reverse(stockRef(invoice));
        invoice.goodsLines().forEach(line -> line.setCostOfGoods(null));

        invoice.setStatus(DocumentStatus.DRAFT);
        invoice.setPostedAt(null);
        return respond(invoiceRepository.save(invoice));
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
        invoice.setWarehouse(warehouseService.resolveForGoods(!invoice.goodsLines().isEmpty(),
                request.warehouseId(), organizationId));
    }

    /**
     * Each goods line takes its quantity FIFO and keeps the cost of what it took.
     */
    private void issueGoods(SalesInvoice invoice) {
        List<SalesInvoiceLine> goodsLines = invoice.goodsLines();
        if (goodsLines.isEmpty()) {
            return;
        }
        List<BigDecimal> costs = stockService.issue(new StockIssue(
                invoice.getOrganization().getId(),
                requireWarehouseId(invoice),
                stockRef(invoice),
                invoice.getTransactionDateTime(),
                "Sales invoice " + invoice.getNumber() + ", " + invoice.getCustomer().getName(),
                stockLines(goodsLines)));
        for (int index = 0; index < goodsLines.size(); index++) {
            goodsLines.get(index).setCostOfGoods(costs.get(index));
        }
    }

    private static Long requireWarehouseId(SalesInvoice invoice) {
        if (invoice.getWarehouse() == null) {
            throw new ValidationException("A warehouse is required for goods lines");
        }
        return invoice.getWarehouse().getId();
    }

    private static List<StockIssueLine> stockLines(List<SalesInvoiceLine> goodsLines) {
        return goodsLines.stream()
                .map(line -> new StockIssueLine(line.getItem().getId(), line.getQuantity()))
                .toList();
    }

    private SalesInvoiceResponse respond(SalesInvoice invoice) {
        return mapper.toResponse(invoice, reservationService.isReserved(stockRef(invoice)));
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

    private static StockDocumentRef stockRef(SalesInvoice invoice) {
        return new StockDocumentRef(SalesInvoice.DOCUMENT_TYPE, invoice.getId());
    }
}
