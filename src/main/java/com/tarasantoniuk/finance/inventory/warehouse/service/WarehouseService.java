package com.tarasantoniuk.finance.inventory.warehouse.service;

import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.inventory.warehouse.dto.WarehouseRequest;
import com.tarasantoniuk.finance.inventory.warehouse.dto.WarehouseResponse;
import com.tarasantoniuk.finance.inventory.warehouse.entity.Warehouse;
import com.tarasantoniuk.finance.inventory.warehouse.exception.DuplicateWarehouseException;
import com.tarasantoniuk.finance.inventory.warehouse.exception.WarehouseNotFoundException;
import com.tarasantoniuk.finance.inventory.warehouse.mapper.WarehouseMapper;
import com.tarasantoniuk.finance.inventory.warehouse.repository.WarehouseRepository;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Warehouses, scoped to the caller's organization (ADMIN sees all). The organization of a warehouse
 * never changes, because its stock belongs to that organization.
 */
@Service
@Transactional(readOnly = true)
public class WarehouseService {

    private final WarehouseRepository warehouseRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationSecurityContext orgContext;
    private final WarehouseMapper mapper;

    public WarehouseService(WarehouseRepository warehouseRepository,
                            OrganizationRepository organizationRepository,
                            OrganizationSecurityContext orgContext,
                            WarehouseMapper mapper) {
        this.warehouseRepository = warehouseRepository;
        this.organizationRepository = organizationRepository;
        this.orgContext = orgContext;
        this.mapper = mapper;
    }

    @Transactional
    public WarehouseResponse create(WarehouseRequest request) {
        Long organizationId = orgContext.resolveOrganizationId(request.organizationId());
        ensureCodeIsFree(organizationId, request.code(), null);

        Warehouse warehouse = new Warehouse();
        warehouse.setOrganization(organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", "id", organizationId)));
        applyEditableFields(request, warehouse);
        return mapper.toResponse(warehouseRepository.save(warehouse));
    }

    public WarehouseResponse getById(Long id) {
        return mapper.toResponse(findAccessible(id));
    }

    public PageResponse<WarehouseResponse> search(boolean activeOnly, int page, int size) {
        Long organizationScope = orgContext.isAdmin() ? null : orgContext.getActiveOrganizationId();
        Page<Warehouse> warehouses = warehouseRepository.search(organizationScope, activeOnly,
                PageRequest.of(page, size, Sort.by("code", "id")));
        return PageResponse.of(warehouses, warehouses.map(mapper::toResponse).getContent());
    }

    @Transactional
    public WarehouseResponse update(Long id, WarehouseRequest request) {
        Warehouse warehouse = findAccessible(id);
        Long organizationId = warehouse.getOrganization().getId();
        if (request.organizationId() != null && !request.organizationId().equals(organizationId)) {
            throw new ValidationException("The organization of a warehouse cannot change");
        }
        ensureCodeIsFree(organizationId, request.code(), warehouse.getId());
        applyEditableFields(request, warehouse);
        return mapper.toResponse(warehouseRepository.save(warehouse));
    }

    /**
     * A warehouse referenced by a document or stock movement cannot be deleted; the foreign key refuses
     * it with 409. Deactivate it instead.
     */
    @Transactional
    public void delete(Long id) {
        warehouseRepository.delete(findAccessible(id));
        warehouseRepository.flush();
    }

    @Transactional
    public WarehouseResponse setActive(Long id, boolean active) {
        Warehouse warehouse = findAccessible(id);
        warehouse.setIsActive(active);
        return mapper.toResponse(warehouseRepository.save(warehouse));
    }

    /**
     * The warehouse a document may use: of the document's organization and active.
     */
    public Warehouse requireUsable(Long warehouseId, Long organizationId) {
        Warehouse warehouse = warehouseRepository.findByIdWithOrganization(warehouseId)
                .orElseThrow(() -> new WarehouseNotFoundException(warehouseId));
        if (!warehouse.getOrganization().getId().equals(organizationId)) {
            throw new ValidationException("Warehouse " + warehouse.getCode() + " belongs to another organization");
        }
        if (!Boolean.TRUE.equals(warehouse.getIsActive())) {
            throw new ValidationException("Warehouse " + warehouse.getCode() + " is inactive");
        }
        return warehouse;
    }

    /**
     * For invoices: a warehouse is required when the invoice has goods lines. Without goods it is
     * optional, so a draft keeps its warehouse while lines are edited.
     */
    public Warehouse resolveForGoods(boolean hasGoods, Long warehouseId, Long organizationId) {
        if (warehouseId == null) {
            if (hasGoods) {
                throw new ValidationException("A warehouse is required for goods lines");
            }
            return null;
        }
        return requireUsable(warehouseId, organizationId);
    }

    private Warehouse findAccessible(Long id) {
        Warehouse warehouse = warehouseRepository.findByIdWithOrganization(id)
                .orElseThrow(() -> new WarehouseNotFoundException(id));
        orgContext.validateAccess(warehouse.getOrganization().getId());
        return warehouse;
    }

    private void ensureCodeIsFree(Long organizationId, String code, Long excludedId) {
        if (warehouseRepository.existsCode(organizationId, code, excludedId)) {
            throw new DuplicateWarehouseException(code);
        }
    }

    private static void applyEditableFields(WarehouseRequest request, Warehouse warehouse) {
        warehouse.setCode(request.code());
        warehouse.setName(request.name());
        warehouse.setAddress(request.address());
    }
}
