package com.tarasantoniuk.finance.core.contract.mapper;

import com.tarasantoniuk.finance.core.contract.dto.ContractResponse;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import org.springframework.stereotype.Component;

@Component
public class ContractMapper {

    public ContractResponse toResponse(Contract contract) {
        return new ContractResponse(
                contract.getId(),
                contract.getOrganization().getId(),
                contract.getCounterparty().getId(),
                contract.getCounterparty().getName(),
                contract.getType(),
                contract.getNumber(),
                contract.getContractDate(),
                contract.getCurrency() != null ? contract.getCurrency().getId() : null,
                contract.getCurrency() != null ? contract.getCurrency().getCode() : null,
                contract.getDescription(),
                contract.getIsActive(),
                contract.getCreatedAt(),
                contract.getUpdatedAt());
    }
}
