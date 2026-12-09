package com.tarasantoniuk.finance.purchase.purchaseorder.service;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.common.document.exception.InvalidDocumentStatusException;
import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import com.tarasantoniuk.finance.core.contract.service.ContractService;
import com.tarasantoniuk.finance.core.currency.repository.CurrencyRepository;
import com.tarasantoniuk.finance.core.invoice.service.InvoiceLineFactory;
import com.tarasantoniuk.finance.core.item.enums.ItemType;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.inventory.warehouse.service.WarehouseService;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.IncomingGoodsLine;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderLineRequest;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderRequest;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderResponse;
import com.tarasantoniuk.finance.purchase.purchaseorder.dto.PurchaseOrderSummary;
import com.tarasantoniuk.finance.purchase.purchaseorder.entity.PurchaseOrder;
import com.tarasantoniuk.finance.purchase.purchaseorder.entity.PurchaseOrderLine;
import com.tarasantoniuk.finance.purchase.purchaseorder.enums.PurchaseOrderStatus;
import com.tarasantoniuk.finance.purchase.purchaseorder.exception.PurchaseOrderNotFoundException;
import com.tarasantoniuk.finance.purchase.purchaseorder.exception.PurchaseOrderQuantityException;
import com.tarasantoniuk.finance.purchase.purchaseorder.mapper.PurchaseOrderMapper;
import com.tarasantoniuk.finance.purchase.purchaseorder.model.OrderDelivery;
import com.tarasantoniuk.finance.purchase.purchaseorder.model.ReceivedQuantity;
import com.tarasantoniuk.finance.purchase.purchaseorder.repository.PurchaseOrderLineRepository;
import com.tarasantoniuk.finance.purchase.purchaseorder.repository.PurchaseOrderRepository;
import com.tarasantoniuk.finance.purchase.supplier.SupplierResolver;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Orders to suppliers. A confirmed order fixes prices and delivery dates; its goods are expected in a
 * warehouse until posted purchase invoices that refer to its lines receive them.
 * Lock order with invoices: invoice → purchase orders (by id) → counterparty → warehouse.
 */
@Service
@Transactional
public class PurchaseOrderService {

    private final PurchaseOrderRepository orderRepository;
    private final PurchaseOrderLineRepository lineRepository;
    private final SupplierResolver supplierResolver;
    private final CurrencyRepository currencyRepository;
    private final InvoiceLineFactory lineFactory;
    private final OrganizationRepository organizationRepository;
    private final ContractService contractService;
    private final WarehouseService warehouseService;
    private final OrganizationSecurityContext orgContext;
    private final PurchaseOrderMapper mapper;

    public PurchaseOrderService(PurchaseOrderRepository orderRepository,
                                PurchaseOrderLineRepository lineRepository,
                                SupplierResolver supplierResolver,
                                CurrencyRepository currencyRepository,
                                InvoiceLineFactory lineFactory,
                                OrganizationRepository organizationRepository,
                                ContractService contractService,
                                WarehouseService warehouseService,
                                OrganizationSecurityContext orgContext,
                                PurchaseOrderMapper mapper) {
        this.orderRepository = orderRepository;
        this.lineRepository = lineRepository;
        this.supplierResolver = supplierResolver;
        this.currencyRepository = currencyRepository;
        this.lineFactory = lineFactory;
        this.organizationRepository = organizationRepository;
        this.contractService = contractService;
        this.warehouseService = warehouseService;
        this.orgContext = orgContext;
        this.mapper = mapper;
    }

    public PurchaseOrderResponse create(PurchaseOrderRequest request) {
        Long organizationId = orgContext.resolveOrganizationId(request.organizationId());
        PurchaseOrder order = new PurchaseOrder();
        order.setOrganization(organizationRepository.getReferenceById(organizationId));
        apply(request, order, organizationId);
        return toResponse(orderRepository.save(order));
    }

    public PurchaseOrderResponse update(Long id, PurchaseOrderRequest request) {
        PurchaseOrder order = findForChange(id);
        requireStatus(order, PurchaseOrderStatus.DRAFT, "update");
        apply(request, order, order.getOrganization().getId());
        return toResponse(orderRepository.save(order));
    }

    public void delete(Long id) {
        PurchaseOrder order = findForChange(id);
        requireStatus(order, PurchaseOrderStatus.DRAFT, "delete");
        orderRepository.delete(order);
    }

    @Transactional(readOnly = true)
    public PurchaseOrderResponse getById(Long id) {
        return toResponse(findWithDetails(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderSummary> search(Long supplierId, PurchaseOrderStatus status, int page, int size) {
        Long organizationScope = orgContext.isAdmin() ? null : orgContext.getActiveOrganizationId();
        Page<PurchaseOrder> orders = orderRepository.search(organizationScope, supplierId, status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "orderDate", "id")));
        return PageResponse.of(orders, orders.map(mapper::toSummary).getContent());
    }

    /**
     * DRAFT → CONFIRMED: prices and delivery dates are fixed, and the goods are expected from now on.
     */
    public PurchaseOrderResponse confirm(Long id) {
        PurchaseOrder order = findForChange(id);
        requireStatus(order, PurchaseOrderStatus.DRAFT, "confirm");
        Long organizationId = order.getOrganization().getId();
        contractService.requireUsable(order.getContract().getId(), organizationId, order.getSupplier().getId(),
                ContractType.SUPPLIER, order.getCurrency().getId());
        for (PurchaseOrderLine line : order.goodsLines()) {
            Warehouse warehouse = line.expectedIn();
            if (warehouse == null) {
                throw new ValidationException("Line " + line.getLineNumber() + ": a warehouse is required for goods");
            }
            warehouseService.requireUsable(warehouse.getId(), organizationId);
        }
        order.setStatus(PurchaseOrderStatus.CONFIRMED);
        order.setConfirmedAt(LocalDateTime.now());
        return toResponse(orderRepository.save(order));
    }

    /**
     * CONFIRMED → DRAFT, to change prices or dates. Refused (409) once purchase invoices refer to the order.
     */
    public PurchaseOrderResponse unconfirm(Long id) {
        PurchaseOrder order = findForChange(id);
        requireStatus(order, PurchaseOrderStatus.CONFIRMED, "unconfirm");
        if (orderRepository.isReferencedByInvoices(order.getId())) {
            throw new InvalidDocumentStatusException("Purchase invoices refer to purchase order #" + order.getId()
                    + "; remove their order lines first");
        }
        order.setStatus(PurchaseOrderStatus.DRAFT);
        order.setConfirmedAt(null);
        return toResponse(orderRepository.save(order));
    }

    /**
     * CONFIRMED → CLOSED: what was not received is no longer expected.
     */
    public PurchaseOrderResponse close(Long id) {
        PurchaseOrder order = findForChange(id);
        requireStatus(order, PurchaseOrderStatus.CONFIRMED, "close");
        order.setStatus(PurchaseOrderStatus.CLOSED);
        return toResponse(orderRepository.save(order));
    }

    /**
     * CLOSED → CONFIRMED. A closed order received nothing more, so something is still left to receive.
     */
    public PurchaseOrderResponse reopen(Long id) {
        PurchaseOrder order = findForChange(id);
        requireStatus(order, PurchaseOrderStatus.CLOSED, "reopen");
        order.setStatus(PurchaseOrderStatus.CONFIRMED);
        return toResponse(orderRepository.save(order));
    }

    /**
     * Goods of confirmed orders not received yet, soonest first. Confirmed goods lines always have a
     * warehouse, because confirmation requires one.
     */
    @Transactional(readOnly = true)
    public List<IncomingGoodsLine> incoming(Long organizationId, Long warehouseId, Long itemId) {
        Long organizationScope = orgContext.resolveOptionalOrganizationId(organizationId);
        List<PurchaseOrderLine> lines = lineRepository.findGoodsLines(PurchaseOrderStatus.CONFIRMED, ItemType.GOODS,
                        organizationScope, itemId).stream()
                .filter(line -> warehouseId == null || line.expectedIn().getId().equals(warehouseId))
                .toList();
        Set<Long> orderIds = lines.stream().map(line -> line.getOrder().getId()).collect(Collectors.toSet());
        Map<Long, BigDecimal> received = received(orderIds);
        return lines.stream()
                .map(line -> mapper.toIncoming(line, received.getOrDefault(line.getId(), BigDecimal.ZERO)))
                .filter(line -> line.remainingQuantity().signum() > 0)
                .sorted(Comparator.comparing(IncomingGoodsLine::deliveryDate)
                        .thenComparing(IncomingGoodsLine::orderId)
                        .thenComparing(IncomingGoodsLine::orderLineId))
                .toList();
    }

    /**
     * The order line a purchase invoice line delivers: a confirmed order of the same organization,
     * supplier and contract, for the same item.
     */
    @Transactional(readOnly = true)
    public PurchaseOrderLine requireDeliverable(Long orderLineId, Long organizationId, Long supplierId,
                                                Long contractId, Long itemId, int invoiceLineNumber) {
        PurchaseOrderLine line = lineRepository.findAllWithOrder(List.of(orderLineId)).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Purchase order line", "id", orderLineId));
        PurchaseOrder order = line.getOrder();
        String prefix = "Line " + invoiceLineNumber + ": purchase order #" + order.getId();
        if (!order.getOrganization().getId().equals(organizationId)) {
            throw new ValidationException(prefix + " belongs to another organization");
        }
        if (!order.getSupplier().getId().equals(supplierId) || !order.getContract().getId().equals(contractId)) {
            throw new ValidationException(prefix + " is under another supplier or contract");
        }
        if (!line.getItem().getId().equals(itemId)) {
            throw new ValidationException(prefix + " line " + line.getLineNumber() + " orders "
                    + line.getItem().getCode() + ", not this item");
        }
        if (order.getStatus() != PurchaseOrderStatus.CONFIRMED) {
            throw new ValidationException(prefix + " is " + order.getStatus() + "; only confirmed orders receive goods");
        }
        return line;
    }

    /**
     * Counts what a posting invoice delivers. Refused while an order is no longer confirmed (409) or when
     * a line would receive more than it still expects (422). Orders received in full become RECEIVED.
     */
    public void receive(List<OrderDelivery> deliveries) {
        if (deliveries.isEmpty()) {
            return;
        }
        Map<Long, BigDecimal> delivered = deliveries.stream()
                .collect(Collectors.toMap(OrderDelivery::orderLineId, OrderDelivery::quantity, BigDecimal::add));
        List<PurchaseOrder> orders = lockOrdersOf(delivered.keySet());
        Map<Long, BigDecimal> received = received(orders.stream().map(PurchaseOrder::getId).toList());
        for (PurchaseOrder order : orders) {
            if (order.getStatus() != PurchaseOrderStatus.CONFIRMED) {
                throw new InvalidDocumentStatusException("Purchase order #" + order.getId() + " is "
                        + order.getStatus() + "; only confirmed orders receive goods");
            }
            for (PurchaseOrderLine line : order.getLines()) {
                BigDecimal bringing = delivered.get(line.getId());
                if (bringing != null) {
                    received.merge(line.getId(), bringing, BigDecimal::add);
                    ensureWithinOrdered(line, received, bringing);
                }
            }
            if (isFullyReceived(order, received)) {
                order.setStatus(PurchaseOrderStatus.RECEIVED);
            }
        }
    }

    /**
     * Gives back what an unposting invoice delivered: a RECEIVED order expects goods again.
     */
    public void release(Collection<Long> orderLineIds) {
        if (orderLineIds.isEmpty()) {
            return;
        }
        for (PurchaseOrder order : lockOrdersOf(orderLineIds)) {
            if (order.getStatus() == PurchaseOrderStatus.RECEIVED) {
                order.setStatus(PurchaseOrderStatus.CONFIRMED);
            }
        }
    }

    private static void ensureWithinOrdered(PurchaseOrderLine line, Map<Long, BigDecimal> received,
                                            BigDecimal bringing) {
        BigDecimal total = received.get(line.getId());
        if (total.compareTo(line.getQuantity()) > 0) {
            throw new PurchaseOrderQuantityException("Purchase order #" + line.getOrder().getId() + " line "
                    + line.getLineNumber() + " (" + line.getItem().getCode() + "): ordered "
                    + line.getQuantity().stripTrailingZeros().toPlainString() + ", already received "
                    + total.subtract(bringing).stripTrailingZeros().toPlainString() + ", this invoice brings "
                    + bringing.stripTrailingZeros().toPlainString());
        }
    }

    private List<PurchaseOrder> lockOrdersOf(Collection<Long> orderLineIds) {
        Set<Long> orderIds = lineRepository.findAllWithOrder(orderLineIds).stream()
                .map(line -> line.getOrder().getId())
                .collect(Collectors.toCollection(TreeSet::new));
        return orderIds.stream().map(this::findForChange).toList();
    }

    private static boolean isFullyReceived(PurchaseOrder order, Map<Long, BigDecimal> received) {
        return order.getLines().stream().allMatch(line ->
                received.getOrDefault(line.getId(), BigDecimal.ZERO).compareTo(line.getQuantity()) >= 0);
    }

    private Map<Long, BigDecimal> received(Collection<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return new HashMap<>();
        }
        return orderRepository.findReceived(orderIds, DocumentStatus.POSTED).stream()
                .collect(Collectors.toMap(ReceivedQuantity::orderLineId, ReceivedQuantity::quantity,
                        BigDecimal::add, HashMap::new));
    }

    private void apply(PurchaseOrderRequest request, PurchaseOrder order, Long organizationId) {
        validateDates(request);
        order.setSupplier(supplierResolver.requireSupplier(request.supplierId()));
        order.setCurrency(currencyRepository.findById(request.currencyId())
                .orElseThrow(() -> new ResourceNotFoundException("Currency", "id", request.currencyId())));
        order.setContract(contractService.requireUsable(request.contractId(), organizationId,
                request.supplierId(), ContractType.SUPPLIER, request.currencyId()));
        order.setOrderDate(request.orderDate());
        order.setDeliveryDate(request.deliveryDate());
        order.setWarehouse(request.warehouseId() != null
                ? warehouseService.requireUsable(request.warehouseId(), organizationId)
                : null);
        order.setDescription(request.note());
        List<PurchaseOrderLine> lines = lineFactory.build(request.lines(), PurchaseOrderLine::new);
        for (int index = 0; index < lines.size(); index++) {
            PurchaseOrderLineRequest lineRequest = request.lines().get(index);
            PurchaseOrderLine line = lines.get(index);
            line.setDeliveryDate(lineRequest.deliveryDate());
            line.setWarehouse(lineRequest.warehouseId() != null
                    ? warehouseService.requireUsable(lineRequest.warehouseId(), organizationId)
                    : null);
        }
        order.replaceLines(lines);
    }

    private static void validateDates(PurchaseOrderRequest request) {
        if (request.deliveryDate().isBefore(request.orderDate())) {
            throw new ValidationException("Delivery date " + request.deliveryDate()
                    + " is before the order date " + request.orderDate());
        }
        for (int index = 0; index < request.lines().size(); index++) {
            PurchaseOrderLineRequest line = request.lines().get(index);
            if (line.deliveryDate() != null && line.deliveryDate().isBefore(request.orderDate())) {
                throw new ValidationException("Line " + (index + 1) + ": delivery date " + line.deliveryDate()
                        + " is before the order date " + request.orderDate());
            }
        }
    }

    private PurchaseOrderResponse toResponse(PurchaseOrder order) {
        return mapper.toResponse(order, received(Set.of(order.getId())));
    }

    private PurchaseOrder findForChange(Long id) {
        orderRepository.findByIdForUpdate(id).orElseThrow(() -> new PurchaseOrderNotFoundException(id));
        return findWithDetails(id);
    }

    private PurchaseOrder findWithDetails(Long id) {
        PurchaseOrder order = orderRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new PurchaseOrderNotFoundException(id));
        orgContext.validateAccess(order.getOrganization().getId());
        return order;
    }

    private static void requireStatus(PurchaseOrder order, PurchaseOrderStatus expected, String operation) {
        if (order.getStatus() != expected) {
            throw new InvalidDocumentStatusException(String.format(
                    "Cannot %s purchase order with status %s. Expected status: %s",
                    operation, order.getStatus(), expected));
        }
    }
}
