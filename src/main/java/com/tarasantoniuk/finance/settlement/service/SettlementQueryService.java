package com.tarasantoniuk.finance.settlement.service;

import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import com.tarasantoniuk.finance.settlement.dto.ContractBalance;
import com.tarasantoniuk.finance.settlement.dto.CounterpartyBalance;
import com.tarasantoniuk.finance.settlement.dto.CounterpartyPayable;
import com.tarasantoniuk.finance.settlement.dto.CounterpartyReceivable;
import com.tarasantoniuk.finance.settlement.dto.OpenItemResponse;
import com.tarasantoniuk.finance.settlement.entity.SettlementOpenItem;
import com.tarasantoniuk.finance.settlement.repository.SettlementOpenItemRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads counterparty settlements, scoped to the caller's organization (ADMIN may see all).
 * Every query reads only the open items, so its cost does not grow with the movement history.
 */
@Service
@Transactional(readOnly = true)
public class SettlementQueryService {

    private final SettlementOpenItemRepository openItemRepository;
    private final OrganizationSecurityContext orgContext;

    public SettlementQueryService(SettlementOpenItemRepository openItemRepository,
                                  OrganizationSecurityContext orgContext) {
        this.openItemRepository = openItemRepository;
        this.orgContext = orgContext;
    }

    public List<CounterpartyPayable> getPayables(Long requestedOrganizationId) {
        Long organizationId = orgContext.resolveOptionalOrganizationId(requestedOrganizationId);
        return openItemRepository.findPayables(organizationId, LocalDate.now());
    }

    public List<CounterpartyReceivable> getReceivables(Long requestedOrganizationId) {
        Long organizationId = orgContext.resolveOptionalOrganizationId(requestedOrganizationId);
        return openItemRepository.findReceivables(organizationId, LocalDate.now());
    }

    public List<OpenItemResponse> getOpenItems(Long counterpartyId, Long requestedOrganizationId) {
        Long organizationId = orgContext.resolveOptionalOrganizationId(requestedOrganizationId);
        LocalDate today = LocalDate.now();
        return openItemRepository.findOpenItems(organizationId, counterpartyId).stream()
                .map(item -> toResponse(item, today))
                .toList();
    }

    /**
     * Balance per counterparty and currency, broken down by contract and then by settlement document.
     */
    public List<CounterpartyBalance> getBalances(Long counterpartyId, Long requestedOrganizationId) {
        Long organizationId = orgContext.resolveOptionalOrganizationId(requestedOrganizationId);
        LocalDate today = LocalDate.now();

        Map<CounterpartyGroup, Map<Contract, List<OpenItemResponse>>> tree = new LinkedHashMap<>();
        for (SettlementOpenItem item : openItemRepository.findForBalances(organizationId, counterpartyId)) {
            CounterpartyGroup group = new CounterpartyGroup(item.getOrganization().getId(),
                    item.getCounterparty().getId(), item.getCounterparty().getName(), item.getCurrency().getCode());
            tree.computeIfAbsent(group, ignored -> new LinkedHashMap<>())
                    .computeIfAbsent(item.getContract(), ignored -> new ArrayList<>())
                    .add(toResponse(item, today));
        }

        return tree.entrySet().stream()
                .map(entry -> toCounterpartyBalance(entry.getKey(), entry.getValue()))
                .toList();
    }

    private static CounterpartyBalance toCounterpartyBalance(CounterpartyGroup group,
                                                             Map<Contract, List<OpenItemResponse>> contracts) {
        List<ContractBalance> contractBalances = contracts.entrySet().stream()
                .map(entry -> toContractBalance(entry.getKey(), entry.getValue()))
                .toList();
        return new CounterpartyBalance(group.organizationId(), group.counterpartyId(), group.counterpartyName(),
                group.currencyCode(),
                sum(contractBalances.stream().map(ContractBalance::balance).toList()),
                sum(contractBalances.stream().map(ContractBalance::overdue).toList()),
                contractBalances);
    }

    private static ContractBalance toContractBalance(Contract contract, List<OpenItemResponse> documents) {
        return new ContractBalance(contract.getId(), contract.getNumber(), contract.getType(),
                sum(documents.stream().map(OpenItemResponse::openAmount).toList()),
                sum(documents.stream().filter(OpenItemResponse::overdue).map(OpenItemResponse::openAmount).toList()),
                documents);
    }

    private static BigDecimal sum(List<BigDecimal> amounts) {
        return amounts.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static OpenItemResponse toResponse(SettlementOpenItem item, LocalDate today) {
        boolean overdue = item.getDueDate() != null && item.getDueDate().isBefore(today);
        Contract contract = item.getContract();
        return new OpenItemResponse(
                item.getSettlementDocumentType(),
                item.getSettlementDocumentId(),
                contract.getId(),
                contract.getNumber(),
                contract.getType(),
                item.getCurrency().getCode(),
                item.getDocumentDate(),
                item.getDueDate(),
                item.getOpenAmount(),
                overdue);
    }

    private record CounterpartyGroup(Long organizationId, Long counterpartyId, String counterpartyName,
                                     String currencyCode) {
    }
}
