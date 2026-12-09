package com.tarasantoniuk.finance.core.contract.service;

import com.tarasantoniuk.finance.common.exception.ResourceNotFoundException;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.contract.dto.ContractRequest;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.contract.enums.ContractType;
import com.tarasantoniuk.finance.core.contract.exception.ContractNotFoundException;
import com.tarasantoniuk.finance.core.contract.mapper.ContractMapper;
import com.tarasantoniuk.finance.core.contract.repository.ContractRepository;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.counterparty.repository.CounterpartyRepository;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.currency.repository.CurrencyRepository;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.core.organization.repository.OrganizationRepository;
import com.tarasantoniuk.finance.security.authorization.OrganizationSecurityContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;

/**
 * The checks a document's contract must pass, the fields fixed at creation and the lookups that
 * the integration tests do not reach.
 */
@ExtendWith(MockitoExtension.class)
class ContractServiceTest {

    private static final long ORGANIZATION_ID = 1L;
    private static final long COUNTERPARTY_ID = 2L;
    private static final long CONTRACT_ID = 3L;
    private static final long CURRENCY_ID = 4L;
    private static final long OTHER_ID = 99L;

    @Mock private ContractRepository contractRepository;
    @Mock private CounterpartyRepository counterpartyRepository;
    @Mock private CurrencyRepository currencyRepository;
    @Mock private OrganizationRepository organizationRepository;
    @Mock private OrganizationSecurityContext orgContext;
    @Spy private ContractMapper mapper = new ContractMapper();

    @InjectMocks
    private ContractService service;

    @Test
    void requireUsable_WithMatchingContract_ShouldReturnIt() {
        Contract contract = contract(currency());
        found(contract);

        assertThat(service.requireUsable(CONTRACT_ID, ORGANIZATION_ID, COUNTERPARTY_ID, ContractType.SUPPLIER,
                CURRENCY_ID)).isSameAs(contract);
    }

    @Test
    void requireUsable_WithUnknownContract_ShouldThrowNotFound() {
        when(contractRepository.findByIdWithDetails(CONTRACT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.requireUsable(CONTRACT_ID, ORGANIZATION_ID, COUNTERPARTY_ID,
                ContractType.SUPPLIER, CURRENCY_ID))
                .isInstanceOf(ContractNotFoundException.class);
    }

    @Test
    void requireUsable_WithAnotherCounterparty_ShouldThrow() {
        found(contract(null));

        assertThatThrownBy(() -> service.requireUsable(CONTRACT_ID, ORGANIZATION_ID, OTHER_ID,
                ContractType.SUPPLIER, CURRENCY_ID))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Contract C-1 is with another counterparty");
    }

    @Test
    void requireUsable_WhenInactive_ShouldThrow() {
        Contract contract = contract(null);
        contract.setIsActive(false);
        found(contract);

        assertThatThrownBy(() -> service.requireUsable(CONTRACT_ID, ORGANIZATION_ID, COUNTERPARTY_ID,
                ContractType.SUPPLIER, CURRENCY_ID))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Contract C-1 is inactive");
    }

    @Test
    void requireUsable_InAnotherCurrency_ShouldThrow() {
        found(contract(currency()));

        assertThatThrownBy(() -> service.requireUsable(CONTRACT_ID, ORGANIZATION_ID, COUNTERPARTY_ID,
                ContractType.SUPPLIER, OTHER_ID))
                .isInstanceOf(ValidationException.class)
                .hasMessage("Contract C-1 is in UAH only");
    }

    @Test
    void create_ForUnknownOrganization_ShouldThrowNotFound() {
        when(orgContext.resolveOrganizationId(null)).thenReturn(ORGANIZATION_ID);
        when(organizationRepository.findById(ORGANIZATION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request(ContractType.SUPPLIER, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Organization");
    }

    @Test
    void create_WithoutCurrency_ShouldAcceptAnyCurrency() {
        createsIn(ORGANIZATION_ID);
        when(contractRepository.save(any(Contract.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.create(request(ContractType.SUPPLIER, null)).currencyId()).isNull();
    }

    @Test
    void create_WithCurrency_ShouldFixIt() {
        Currency currency = currency();
        createsIn(ORGANIZATION_ID);
        when(currencyRepository.findById(CURRENCY_ID)).thenReturn(Optional.of(currency));
        when(contractRepository.save(any(Contract.class))).thenAnswer(invocation -> invocation.getArgument(0));

        assertThat(service.create(request(ContractType.SUPPLIER, CURRENCY_ID)).currencyId()).isEqualTo(CURRENCY_ID);
    }

    @Test
    void create_WithUnknownCurrency_ShouldThrowNotFound() {
        createsIn(ORGANIZATION_ID);
        when(currencyRepository.findById(CURRENCY_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request(ContractType.SUPPLIER, CURRENCY_ID)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Currency");
    }

    @Test
    void create_ForUnknownCounterparty_ShouldThrowNotFound() {
        when(orgContext.resolveOrganizationId(null)).thenReturn(ORGANIZATION_ID);
        when(organizationRepository.findById(ORGANIZATION_ID)).thenReturn(Optional.of(organization()));
        when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request(ContractType.SUPPLIER, null)))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Counterparty");
    }

    @Test
    void update_ChangingCurrency_ShouldThrow() {
        found(contract(currency()));

        assertThatThrownBy(() -> service.update(CONTRACT_ID, request(ContractType.SUPPLIER, null)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot change");
    }

    @Test
    void update_ChangingCounterparty_ShouldThrow() {
        found(contract(null));
        ContractRequest request = new ContractRequest(null, OTHER_ID, ContractType.SUPPLIER, "C-1",
                LocalDate.of(2026, 1, 1), null, null);

        assertThatThrownBy(() -> service.update(CONTRACT_ID, request))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("cannot change");
    }

    @Test
    void update_KeepingFixedFieldsWithCurrency_ShouldSave() {
        Contract contract = contract(currency());
        found(contract);
        when(contractRepository.save(contract)).thenReturn(contract);

        assertThat(service.update(CONTRACT_ID, request(ContractType.SUPPLIER, CURRENCY_ID)).number()).isEqualTo("C-1");
    }

    @Test
    void getById_ShouldCheckAccess() {
        found(contract(null));

        assertThat(service.getById(CONTRACT_ID).id()).isEqualTo(CONTRACT_ID);
    }

    @Test
    void getById_OfUnknownContract_ShouldThrowNotFound() {
        when(contractRepository.findByIdWithDetails(CONTRACT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(CONTRACT_ID)).isInstanceOf(ContractNotFoundException.class);
    }

    @Test
    void search_AsAdmin_ShouldNotScopeByOrganization() {
        Page<Contract> page = new PageImpl<>(List.of(contract(null)));
        when(orgContext.isAdmin()).thenReturn(true);
        when(contractRepository.search(isNull(), eq(COUNTERPARTY_ID), eq(ContractType.SUPPLIER), eq(true), any()))
                .thenReturn(page);

        assertThat(service.search(COUNTERPARTY_ID, ContractType.SUPPLIER, true, 0, 20).getContent()).hasSize(1);
    }

    private void found(Contract contract) {
        when(contractRepository.findByIdWithDetails(CONTRACT_ID)).thenReturn(Optional.of(contract));
    }

    private void createsIn(long organizationId) {
        when(orgContext.resolveOrganizationId(null)).thenReturn(organizationId);
        when(organizationRepository.findById(organizationId)).thenReturn(Optional.of(organization()));
        when(counterpartyRepository.findById(COUNTERPARTY_ID)).thenReturn(Optional.of(counterparty()));
    }

    private static ContractRequest request(ContractType type, Long currencyId) {
        return new ContractRequest(null, COUNTERPARTY_ID, type, "C-1", LocalDate.of(2026, 1, 1), currencyId, null);
    }

    private static Contract contract(Currency currency) {
        Contract contract = new Contract();
        contract.setId(CONTRACT_ID);
        contract.setNumber("C-1");
        contract.setType(ContractType.SUPPLIER);
        contract.setContractDate(LocalDate.of(2026, 1, 1));
        contract.setOrganization(organization());
        contract.setCounterparty(counterparty());
        contract.setCurrency(currency);
        return contract;
    }

    private static Organization organization() {
        Organization organization = new Organization();
        organization.setId(ORGANIZATION_ID);
        return organization;
    }

    private static Counterparty counterparty() {
        Counterparty counterparty = new Counterparty();
        counterparty.setId(COUNTERPARTY_ID);
        return counterparty;
    }

    private static Currency currency() {
        Currency currency = new Currency();
        currency.setId(CURRENCY_ID);
        currency.setCode("UAH");
        return currency;
    }
}
