package com.tarasantoniuk.finance.core.contract.service;

import com.tarasantoniuk.finance.common.dto.PageResponse;
import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.contract.dto.ContractRequest;
import com.tarasantoniuk.finance.core.contract.dto.ContractResponse;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import com.tarasantoniuk.finance.core.contract.exception.ContractNotFoundException;
import com.tarasantoniuk.finance.core.contract.exception.DuplicateContractException;
import com.tarasantoniuk.finance.core.contract.mapper.ContractMapper;
import com.tarasantoniuk.finance.core.contract.repository.ContractRepository;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.counterparty.repository.CounterpartyRepository;
import com.tarasantoniuk.finance.core.currency.repository.CurrencyRepository;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

/**
 * Contracts, scoped to the caller's organization (ADMIN sees all). Counterparty, type and currency
 * are fixed at creation, because posted documents and settlements rely on them; a different deal is
 * a new contract.
 */
@Service
@Transactional(readOnly = true)
public class ContractService {

    private final ContractRepository contractRepository;
    private final CounterpartyRepository counterpartyRepository;
    private final CurrencyRepository currencyRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationSecurityContext orgContext;
    private final ContractMapper mapper;

    public ContractService(ContractRepository contractRepository,
                           CounterpartyRepository counterpartyRepository,
                           CurrencyRepository currencyRepository,
                           OrganizationRepository organizationRepository,
                           OrganizationSecurityContext orgContext,
                           ContractMapper mapper) {
        this.contractRepository = contractRepository;
        this.counterpartyRepository = counterpartyRepository;
        this.currencyRepository = currencyRepository;
        this.organizationRepository = organizationRepository;
        this.orgContext = orgContext;
        this.mapper = mapper;
    }

    @Transactional
    public ContractResponse create(ContractRequest request) {
        Long organizationId = orgContext.resolveOrganizationId(request.organizationId());
        ensureNumberIsFree(organizationId, request.counterpartyId(), request.number(), null);

        Contract contract = new Contract();
        contract.setOrganization(organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", "id", organizationId)));
        contract.setCounterparty(findCounterparty(request.counterpartyId()));
        contract.setType(request.type());
        if (request.currencyId() != null) {
            contract.setCurrency(currencyRepository.findById(request.currencyId())
                    .orElseThrow(() -> new ResourceNotFoundException("Currency", "id", request.currencyId())));
        }
        applyEditableFields(request, contract);
        return mapper.toResponse(contractRepository.save(contract));
    }

    public ContractResponse getById(Long id) {
        return mapper.toResponse(findAccessible(id));
    }

    public PageResponse<ContractResponse> search(Long counterpartyId, ContractType type, boolean activeOnly,
                                                 int page, int size) {
        Long organizationScope = orgContext.isAdmin() ? null : orgContext.getActiveOrganizationId();
        Page<Contract> contracts = contractRepository.search(organizationScope, counterpartyId, type, activeOnly,
                PageRequest.of(page, size, Sort.by("contractDate", "id")));
        return PageResponse.of(contracts, contracts.map(mapper::toResponse).getContent());
    }

    @Transactional
    public ContractResponse update(Long id, ContractRequest request) {
        Contract contract = findAccessible(id);
        ensureFixedFieldsUnchanged(contract, request);
        ensureNumberIsFree(contract.getOrganization().getId(), contract.getCounterparty().getId(),
                request.number(), contract.getId());
        applyEditableFields(request, contract);
        return mapper.toResponse(contractRepository.save(contract));
    }

    /**
     * A contract referenced by a document or settlement cannot be deleted; the foreign key refuses it
     * with 409. Deactivate it instead.
     */
    @Transactional
    public void delete(Long id) {
        contractRepository.delete(findAccessible(id));
        contractRepository.flush();
    }

    @Transactional
    public ContractResponse setActive(Long id, boolean active) {
        Contract contract = findAccessible(id);
        contract.setIsActive(active);
        return mapper.toResponse(contractRepository.save(contract));
    }

    /**
     * The contract a document may use: the document's organization and counterparty, the expected
     * type, active, and in the document's currency when the contract fixes one.
     */
    public Contract requireUsable(Long contractId, Long organizationId, Long counterpartyId,
                                  ContractType expectedType, Long currencyId) {
        if (contractId == null) {
            throw new ValidationException("A " + expectedType + " contract is required");
        }
        Contract contract = contractRepository.findByIdWithDetails(contractId)
                .orElseThrow(() -> new ContractNotFoundException(contractId));
        String label = "Contract " + contract.getNumber();
        if (!contract.getOrganization().getId().equals(organizationId)) {
            throw new ValidationException(label + " belongs to another organization");
        }
        if (!contract.getCounterparty().getId().equals(counterpartyId)) {
            throw new ValidationException(label + " is with another counterparty");
        }
        if (contract.getType() != expectedType) {
            throw new ValidationException(label + " is a " + contract.getType() + " contract, "
                    + expectedType + " is required");
        }
        if (!Boolean.TRUE.equals(contract.getIsActive())) {
            throw new ValidationException(label + " is inactive");
        }
        if (contract.getCurrency() != null && !contract.getCurrency().getId().equals(currencyId)) {
            throw new ValidationException(label + " is in " + contract.getCurrency().getCode() + " only");
        }
        return contract;
    }

    /**
     * For document types that may or may not write settlements (bank payments and receipts): the
     * contract is required when the type writes settlements and must be absent otherwise.
     */
    public Contract resolveForSettlement(boolean writesSettlements, Long contractId, Long organizationId,
                                         Long counterpartyId, ContractType expectedType, Long currencyId) {
        if (writesSettlements) {
            return requireUsable(contractId, organizationId, counterpartyId, expectedType, currencyId);
        }
        if (contractId != null) {
            throw new ValidationException("A contract is only set on documents that change counterparty settlements");
        }
        return null;
    }

    private Contract findAccessible(Long id) {
        Contract contract = contractRepository.findByIdWithDetails(id)
                .orElseThrow(() -> new ContractNotFoundException(id));
        orgContext.validateAccess(contract.getOrganization().getId());
        return contract;
    }

    private Counterparty findCounterparty(Long counterpartyId) {
        return counterpartyRepository.findById(counterpartyId)
                .orElseThrow(() -> new ResourceNotFoundException("Counterparty", "id", counterpartyId));
    }

    private void ensureNumberIsFree(Long organizationId, Long counterpartyId, String number, Long excludedId) {
        if (contractRepository.existsNumber(organizationId, counterpartyId, number, excludedId)) {
            throw new DuplicateContractException(number);
        }
    }

    private static void ensureFixedFieldsUnchanged(Contract contract, ContractRequest request) {
        Long currentCurrencyId = contract.getCurrency() != null ? contract.getCurrency().getId() : null;
        boolean changed = !contract.getCounterparty().getId().equals(request.counterpartyId())
                || contract.getType() != request.type()
                || !Objects.equals(currentCurrencyId, request.currencyId());
        if (changed) {
            throw new ValidationException("Counterparty, type and currency of a contract cannot change; create a new contract");
        }
    }

    private static void applyEditableFields(ContractRequest request, Contract contract) {
        contract.setNumber(request.number());
        contract.setContractDate(request.contractDate());
        contract.setDescription(request.description());
    }
}
