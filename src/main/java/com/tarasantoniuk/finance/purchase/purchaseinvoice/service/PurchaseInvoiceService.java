package com.tarasantoniuk.finance.purchase.purchaseinvoice.service;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.common.document.exception.InvalidDocumentStatusException;
import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import com.tarasantoniuk.finance.core.contract.service.ContractService;
import com.tarasantoniuk.finance.core.currency.repository.CurrencyRepository;
import com.tarasantoniuk.finance.core.invoice.service.InvoiceLineFactory;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.inventory.stock.model.StockDocumentRef;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceipt;
import com.tarasantoniuk.finance.inventory.stock.model.StockReceiptLine;
import com.tarasantoniuk.finance.inventory.stock.service.StockService;
import com.tarasantoniuk.finance.inventory.warehouse.service.WarehouseService;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.dto.PurchaseInvoiceRequest;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.dto.PurchaseInvoiceResponse;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.dto.PurchaseInvoiceSummary;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.entity.PurchaseInvoice;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.entity.PurchaseInvoiceLine;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.exception.DuplicateSupplierInvoiceException;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.exception.PurchaseInvoiceNotFoundException;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.mapper.PurchaseInvoiceMapper;
import com.tarasantoniuk.finance.purchase.purchaseinvoice.repository.PurchaseInvoiceRepository;
import com.tarasantoniuk.finance.purchase.purchaseorder.model.OrderDelivery;
import com.tarasantoniuk.finance.purchase.purchaseorder.service.PurchaseOrderService;
import com.tarasantoniuk.finance.purchase.supplier.SupplierResolver;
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

/**
 * Purchase invoices: DRAFT documents are edited freely; posting opens the debt to the supplier in
 * counterparty settlements and receives the goods lines into the warehouse as a lot, unposting reverses
 * both. Every status change and edit locks the invoice row.
 */
@Service
@Transactional
public class PurchaseInvoiceService {

    private final PurchaseInvoiceRepository invoiceRepository;
    private final SupplierResolver supplierResolver;
    private final PurchaseOrderService orderService;
    private final CurrencyRepository currencyRepository;
    private final InvoiceLineFactory lineFactory;
    private final OrganizationRepository organizationRepository;
    private final SettlementService settlementService;
    private final ContractService contractService;
    private final WarehouseService warehouseService;
    private final StockService stockService;
    private final OrganizationSecurityContext orgContext;
    private final PurchaseInvoiceMapper mapper;

    public PurchaseInvoiceService(PurchaseInvoiceRepository invoiceRepository,
                                  SupplierResolver supplierResolver,
                                  PurchaseOrderService orderService,
                                  CurrencyRepository currencyRepository,
                                  InvoiceLineFactory lineFactory,
                                  OrganizationRepository organizationRepository,
                                  SettlementService settlementService,
                                  ContractService contractService,
                                  WarehouseService warehouseService,
                                  StockService stockService,
                                  OrganizationSecurityContext orgContext,
                                  PurchaseInvoiceMapper mapper) {
        this.invoiceRepository = invoiceRepository;
        this.supplierResolver = supplierResolver;
        this.orderService = orderService;
        this.currencyRepository = currencyRepository;
        this.lineFactory = lineFactory;
        this.organizationRepository = organizationRepository;
        this.settlementService = settlementService;
        this.contractService = contractService;
        this.warehouseService = warehouseService;
        this.stockService = stockService;
        this.orgContext = orgContext;
        this.mapper = mapper;
    }

    public PurchaseInvoiceResponse create(PurchaseInvoiceRequest request) {
        Long organizationId = orgContext.resolveOrganizationId(request.organizationId());
        PurchaseInvoice invoice = new PurchaseInvoice();
        invoice.setOrganization(organizationRepository.getReferenceById(organizationId));
        apply(request, invoice, organizationId);
        return mapper.toResponse(invoiceRepository.save(invoice));
    }

    public PurchaseInvoiceResponse update(Long id, PurchaseInvoiceRequest request) {
        PurchaseInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "update");
        apply(request, invoice, invoice.getOrganization().getId());
        return mapper.toResponse(invoiceRepository.save(invoice));
    }

    public void delete(Long id) {
        PurchaseInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "delete");
        invoiceRepository.delete(invoice);
    }

    @Transactional(readOnly = true)
    public PurchaseInvoiceResponse getById(Long id) {
        return mapper.toResponse(findWithDetails(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseInvoiceSummary> search(Long supplierId, DocumentStatus status, int page, int size) {
        Long organizationScope = orgContext.isAdmin() ? null : orgContext.getActiveOrganizationId();
        Page<PurchaseInvoice> invoices = invoiceRepository.search(organizationScope, supplierId, status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "issueDate", "id")));
        return PageResponse.of(invoices, invoices.map(mapper::toSummary).getContent());
    }

    public PurchaseInvoiceResponse post(Long id) {
        PurchaseInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.DRAFT, "post");
        if (invoice.getTotalGross().signum() <= 0) {
            throw new ValidationException("Invoice total must be positive to post");
        }

        orderService.receive(orderDeliveries(invoice));
        settlementService.postInvoice(settlementKey(invoice), documentRef(invoice),
                invoice.getTransactionDateTime(), invoice.getDueDate(), invoice.getTotalGross());
        receiveGoods(invoice);

        invoice.setStatus(DocumentStatus.POSTED);
        invoice.setPostedAt(LocalDateTime.now());
        return mapper.toResponse(invoiceRepository.save(invoice));
    }

    /**
     * Refused with 409 by settlements while payments are allocated to the invoice, and by stock while
     * goods of its lot were issued.
     */
    public PurchaseInvoiceResponse unpost(Long id) {
        PurchaseInvoice invoice = findForChange(id);
        requireStatus(invoice, DocumentStatus.POSTED, "unpost");

        orderService.release(orderLineIds(invoice));
        settlementService.reverse(documentRef(invoice));
        stockService.reverse(stockRef(invoice));

        invoice.setStatus(DocumentStatus.DRAFT);
        invoice.setPostedAt(null);
        return mapper.toResponse(invoiceRepository.save(invoice));
    }

    private void apply(PurchaseInvoiceRequest request, PurchaseInvoice invoice, Long organizationId) {
        if (request.dueDate() != null && request.dueDate().isBefore(request.issueDate())) {
            throw new ValidationException("Due date " + request.dueDate()
                    + " is before the issue date " + request.issueDate());
        }
        if (invoiceRepository.existsSupplierInvoiceNumber(organizationId, request.supplierId(),
                request.supplierInvoiceNumber(), invoice.getId())) {
            throw new DuplicateSupplierInvoiceException(request.supplierInvoiceNumber());
        }

        invoice.setSupplier(supplierResolver.requireSupplier(request.supplierId()));
        invoice.setCurrency(currencyRepository.findById(request.currencyId())
                .orElseThrow(() -> new ResourceNotFoundException("Currency", "id", request.currencyId())));
        invoice.setContract(contractService.requireUsable(request.contractId(), organizationId,
                request.supplierId(), ContractType.SUPPLIER, request.currencyId()));
        invoice.setSupplierInvoiceNumber(request.supplierInvoiceNumber());
        invoice.setIssueDate(request.issueDate());
        invoice.setDueDate(request.dueDate());
        invoice.setTransactionDateTime(request.postingDateTime() != null
                ? request.postingDateTime()
                : request.issueDate().atStartOfDay());
        invoice.setBuyerReference(request.buyerReference());
        invoice.setDescription(request.note());
        invoice.replaceLines(linkOrders(request, lineFactory.build(request.lines(), PurchaseInvoiceLine::new),
                organizationId));
        invoice.setWarehouse(warehouseService.resolveForGoods(!invoice.goodsLines().isEmpty(),
                request.warehouseId(), organizationId));
    }

    /**
     * The invoice becomes the lot of each item on its goods lines; the cost is the net amount, because
     * VAT is recovered.
     */
    private void receiveGoods(PurchaseInvoice invoice) {
        List<PurchaseInvoiceLine> goodsLines = invoice.goodsLines();
        if (goodsLines.isEmpty()) {
            return;
        }
        if (invoice.getWarehouse() == null) {
            throw new ValidationException("A warehouse is required for goods lines");
        }
        stockService.receive(new StockReceipt(
                invoice.getOrganization().getId(),
                invoice.getWarehouse().getId(),
                stockRef(invoice),
                invoice.getTransactionDateTime(),
                invoice.getCurrency().getId(),
                lotLabel(invoice),
                invoice.getSupplier().getId(),
                goodsLines.stream()
                        .map(line -> new StockReceiptLine(line.getItem().getId(), line.getQuantity(), line.getLineNet()))
                        .toList()));
    }

    private static String lotLabel(PurchaseInvoice invoice) {
        return "Purchase invoice " + invoice.getSupplierInvoiceNumber() + ", " + invoice.getSupplier().getName();
    }

    private List<PurchaseInvoiceLine> linkOrders(PurchaseInvoiceRequest request, List<PurchaseInvoiceLine> lines,
                                                 Long organizationId) {
        for (int index = 0; index < lines.size(); index++) {
            Long orderLineId = request.lines().get(index).purchaseOrderLineId();
            if (orderLineId != null) {
                lines.get(index).setPurchaseOrderLine(orderService.requireDeliverable(orderLineId, organizationId,
                        request.supplierId(), request.contractId(), request.lines().get(index).itemId(), index + 1));
            }
        }
        return lines;
    }

    private static List<OrderDelivery> orderDeliveries(PurchaseInvoice invoice) {
        return invoice.getLines().stream()
                .filter(line -> line.getPurchaseOrderLine() != null)
                .map(line -> new OrderDelivery(line.getPurchaseOrderLine().getId(), line.getQuantity()))
                .toList();
    }

    private static List<Long> orderLineIds(PurchaseInvoice invoice) {
        return invoice.getLines().stream()
                .filter(line -> line.getPurchaseOrderLine() != null)
                .map(line -> line.getPurchaseOrderLine().getId())
                .toList();
    }

    private PurchaseInvoice findForChange(Long id) {
        invoiceRepository.findByIdForUpdate(id).orElseThrow(() -> new PurchaseInvoiceNotFoundException(id));
        return findWithDetails(id);
    }

    private PurchaseInvoice findWithDetails(Long id) {
        PurchaseInvoice invoice = invoiceRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new PurchaseInvoiceNotFoundException(id));
        orgContext.validateAccess(invoice.getOrganization().getId());
        return invoice;
    }

    private static void requireStatus(PurchaseInvoice invoice, DocumentStatus expected, String operation) {
        if (invoice.getStatus() != expected) {
            throw new InvalidDocumentStatusException(invoice.getStatus(), expected, operation);
        }
    }

    private static SettlementKey settlementKey(PurchaseInvoice invoice) {
        return new SettlementKey(invoice.getOrganization().getId(), invoice.getSupplier().getId(),
                invoice.getContract().getId(), invoice.getCurrency().getId());
    }

    private static DocumentRef documentRef(PurchaseInvoice invoice) {
        return new DocumentRef(PurchaseInvoice.DOCUMENT_TYPE, invoice.getId());
    }

    private static StockDocumentRef stockRef(PurchaseInvoice invoice) {
        return new StockDocumentRef(PurchaseInvoice.DOCUMENT_TYPE, invoice.getId());
    }
}
