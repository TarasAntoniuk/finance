package com.tarasantoniuk.finance.inventory.transfer.service;

import com.tarasantoniuk.finance.common.document.enums.DocumentStatus;
import com.tarasantoniuk.finance.common.document.exception.InvalidDocumentStatusException;
import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.enums.ItemType;
import com.tarasantoniuk.finance.core.item.exception.ItemNotFoundException;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.inventory.stock.entity.InventoryLot;
import com.tarasantoniuk.finance.inventory.stock.model.StockDocumentRef;
import com.tarasantoniuk.finance.inventory.stock.model.StockMove;
import com.tarasantoniuk.finance.inventory.stock.model.StockMoveLine;
import com.tarasantoniuk.finance.inventory.stock.repository.InventoryLotRepository;
import com.tarasantoniuk.finance.inventory.stock.service.StockService;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferLineRequest;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferRequest;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferResponse;
import com.tarasantoniuk.finance.inventory.transfer.dto.StockTransferSummary;
import com.tarasantoniuk.finance.inventory.transfer.entity.StockTransfer;
import com.tarasantoniuk.finance.inventory.transfer.entity.StockTransferLine;
import com.tarasantoniuk.finance.inventory.transfer.exception.StockTransferNotFoundException;
import com.tarasantoniuk.finance.inventory.transfer.mapper.StockTransferMapper;
import com.tarasantoniuk.finance.inventory.transfer.repository.StockTransferRepository;
import com.tarasantoniuk.finance.inventory.warehouse.service.WarehouseService;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Transfers between warehouses of one organization. Drafts are free to edit; posting moves the lots,
 * unposting moves them back while the target warehouse still has them.
 */
@Service
@Transactional
public class StockTransferService {

    private final StockTransferRepository transferRepository;
    private final OrganizationRepository organizationRepository;
    private final ItemRepository itemRepository;
    private final InventoryLotRepository lotRepository;
    private final WarehouseService warehouseService;
    private final StockService stockService;
    private final OrganizationSecurityContext orgContext;
    private final StockTransferMapper mapper;

    public StockTransferService(StockTransferRepository transferRepository,
                                OrganizationRepository organizationRepository,
                                ItemRepository itemRepository,
                                InventoryLotRepository lotRepository,
                                WarehouseService warehouseService,
                                StockService stockService,
                                OrganizationSecurityContext orgContext,
                                StockTransferMapper mapper) {
        this.transferRepository = transferRepository;
        this.organizationRepository = organizationRepository;
        this.itemRepository = itemRepository;
        this.lotRepository = lotRepository;
        this.warehouseService = warehouseService;
        this.stockService = stockService;
        this.orgContext = orgContext;
        this.mapper = mapper;
    }

    public StockTransferResponse create(StockTransferRequest request) {
        Long organizationId = orgContext.resolveOrganizationId(request.organizationId());
        StockTransfer transfer = new StockTransfer();
        transfer.setOrganization(organizationRepository.getReferenceById(organizationId));
        apply(request, transfer, organizationId);
        return mapper.toResponse(transferRepository.save(transfer));
    }

    @Transactional(readOnly = true)
    public StockTransferResponse getById(Long id) {
        return mapper.toResponse(findWithDetails(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<StockTransferSummary> search(Long warehouseId, DocumentStatus status, int page, int size) {
        Long organizationScope = orgContext.isAdmin() ? null : orgContext.getActiveOrganizationId();
        Page<StockTransfer> transfers = transferRepository.search(organizationScope, warehouseId, status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "transferDate", "id")));
        return PageResponse.of(transfers, transfers.map(mapper::toSummary).getContent());
    }

    public StockTransferResponse update(Long id, StockTransferRequest request) {
        StockTransfer transfer = findForChange(id);
        requireStatus(transfer, DocumentStatus.DRAFT, "update");
        apply(request, transfer, transfer.getOrganization().getId());
        return mapper.toResponse(transferRepository.save(transfer));
    }

    public void delete(Long id) {
        StockTransfer transfer = findForChange(id);
        requireStatus(transfer, DocumentStatus.DRAFT, "delete");
        transferRepository.delete(transfer);
    }

    /**
     * Warehouses are checked again: one of them may have been deactivated since the draft was saved.
     */
    public StockTransferResponse post(Long id) {
        StockTransfer transfer = findForChange(id);
        requireStatus(transfer, DocumentStatus.DRAFT, "post");
        Long organizationId = transfer.getOrganization().getId();
        warehouseService.requireUsable(transfer.getSourceWarehouse().getId(), organizationId);
        warehouseService.requireUsable(transfer.getTargetWarehouse().getId(), organizationId);

        List<StockTransferLine> lines = transfer.getLines();
        List<BigDecimal> costs = stockService.transfer(new StockMove(
                organizationId,
                transfer.getSourceWarehouse().getId(),
                transfer.getTargetWarehouse().getId(),
                stockRef(transfer),
                transfer.getTransactionDateTime(),
                label(transfer),
                lines.stream().map(StockTransferService::moveLine).toList()));
        for (int index = 0; index < lines.size(); index++) {
            lines.get(index).setCost(costs.get(index));
        }

        transfer.setStatus(DocumentStatus.POSTED);
        transfer.setPostedAt(LocalDateTime.now());
        return mapper.toResponse(transferRepository.save(transfer));
    }

    /**
     * Refused with 409 while the target warehouse has already issued or moved on the goods.
     */
    public StockTransferResponse unpost(Long id) {
        StockTransfer transfer = findForChange(id);
        requireStatus(transfer, DocumentStatus.POSTED, "unpost");

        stockService.reverse(stockRef(transfer));
        transfer.getLines().forEach(line -> line.setCost(null));

        transfer.setStatus(DocumentStatus.DRAFT);
        transfer.setPostedAt(null);
        return mapper.toResponse(transferRepository.save(transfer));
    }

    private void apply(StockTransferRequest request, StockTransfer transfer, Long organizationId) {
        if (request.sourceWarehouseId().equals(request.targetWarehouseId())) {
            throw new ValidationException("Source and target warehouse must differ");
        }
        transfer.setSourceWarehouse(warehouseService.requireUsable(request.sourceWarehouseId(), organizationId));
        transfer.setTargetWarehouse(warehouseService.requireUsable(request.targetWarehouseId(), organizationId));
        transfer.setTransferDate(request.transferDate());
        transfer.setTransactionDateTime(request.postingDateTime() != null
                ? request.postingDateTime()
                : request.transferDate().atStartOfDay());
        transfer.setDescription(request.note());

        List<StockTransferLine> lines = new ArrayList<>(request.lines().size());
        for (int index = 0; index < request.lines().size(); index++) {
            lines.add(buildLine(request.lines().get(index), index + 1, organizationId));
        }
        transfer.replaceLines(lines);
    }

    private StockTransferLine buildLine(StockTransferLineRequest request, int lineNumber, Long organizationId) {
        Item item = itemRepository.findById(request.itemId())
                .orElseThrow(() -> new ItemNotFoundException(request.itemId()));
        if (item.getType() != ItemType.GOODS) {
            throw new ValidationException("Line " + lineNumber + ": item " + item.getCode()
                    + " is a service; only goods can be transferred");
        }
        if (!Boolean.TRUE.equals(item.getIsActive())) {
            throw new ValidationException("Line " + lineNumber + ": item " + item.getCode() + " is inactive");
        }
        StockTransferLine line = new StockTransferLine();
        line.setItem(item);
        line.setLot(request.lotId() != null ? findLot(request.lotId(), item, organizationId, lineNumber) : null);
        line.setQuantity(request.quantity());
        return line;
    }

    private InventoryLot findLot(Long lotId, Item item, Long organizationId, int lineNumber) {
        InventoryLot lot = lotRepository.findById(lotId)
                .orElseThrow(() -> new ValidationException("Line " + lineNumber + ": lot #" + lotId + " does not exist"));
        if (!lot.getOrganization().getId().equals(organizationId)) {
            throw new ValidationException("Line " + lineNumber + ": lot #" + lotId + " belongs to another organization");
        }
        if (!lot.getItem().getId().equals(item.getId())) {
            throw new ValidationException("Line " + lineNumber + ": lot \"" + lot.getLabel() + "\" is not a lot of item "
                    + item.getCode());
        }
        return lot;
    }

    private static StockMoveLine moveLine(StockTransferLine line) {
        return new StockMoveLine(line.getItem().getId(), line.getLot() != null ? line.getLot().getId() : null,
                line.getQuantity());
    }

    private static String label(StockTransfer transfer) {
        return "Stock transfer #" + transfer.getId() + ", " + transfer.getSourceWarehouse().getCode()
                + " → " + transfer.getTargetWarehouse().getCode();
    }

    private StockTransfer findForChange(Long id) {
        transferRepository.findByIdForUpdate(id).orElseThrow(() -> new StockTransferNotFoundException(id));
        return findWithDetails(id);
    }

    private StockTransfer findWithDetails(Long id) {
        StockTransfer transfer = transferRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new StockTransferNotFoundException(id));
        orgContext.validateAccess(transfer.getOrganization().getId());
        return transfer;
    }

    private static void requireStatus(StockTransfer transfer, DocumentStatus expected, String operation) {
        if (transfer.getStatus() != expected) {
            throw new InvalidDocumentStatusException(transfer.getStatus(), expected, operation);
        }
    }

    private static StockDocumentRef stockRef(StockTransfer transfer) {
        return new StockDocumentRef(StockTransfer.DOCUMENT_TYPE, transfer.getId());
    }
}
