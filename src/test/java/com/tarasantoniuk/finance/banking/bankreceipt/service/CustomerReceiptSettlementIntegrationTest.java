package com.tarasantoniuk.finance.banking.bankreceipt.service;

import com.tarasantoniuk.finance.banking.bank.entity.Bank;
import com.tarasantoniuk.finance.banking.bankaccount.entity.BankAccount;
import com.tarasantoniuk.finance.banking.bankaccountbalance.service.BankAccountBalanceService;
import com.tarasantoniuk.finance.banking.bankpayment.dto.BankPaymentRequestDto;
import com.tarasantoniuk.finance.banking.bankpayment.enums.PaymentType;
import com.tarasantoniuk.finance.banking.bankpayment.service.BankPaymentService;
import com.tarasantoniuk.finance.banking.bankreceipt.dto.BankReceiptRequestDto;
import com.tarasantoniuk.finance.banking.bankreceipt.dto.BankReceiptResponseDto;
import com.tarasantoniuk.finance.banking.bankreceipt.dto.SalesInvoiceAllocationDto;
import com.tarasantoniuk.finance.banking.bankreceipt.entity.BankReceipt;
import com.tarasantoniuk.finance.banking.bankreceipt.enums.ReceiptType;
import com.tarasantoniuk.finance.banking.bankreceipt.repository.BankReceiptRepository;
import com.tarasantoniuk.finance.banking.common.TestDataCleanerBanking;
import com.tarasantoniuk.finance.banking.common.TestDataFactoryBanking;
import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.common.exception.ValidationException;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.country.entity.Country;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import com.tarasantoniuk.finance.settlement.dto.CounterpartyReceivable;
import com.tarasantoniuk.finance.settlement.dto.OpenItemResponse;
import com.tarasantoniuk.finance.settlement.exception.SettlementConflictException;
import com.tarasantoniuk.finance.settlement.model.DocumentRef;
import com.tarasantoniuk.finance.settlement.model.SettlementDocumentTypes;
import com.tarasantoniuk.finance.settlement.model.SettlementKey;
import com.tarasantoniuk.finance.settlement.service.SettlementQueryService;
import com.tarasantoniuk.finance.settlement.service.SettlementService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

/**
 * Customer payments settle sales invoices and leave the rest as the customer's advance; customer refunds
 * return unused advances. Runs without a test-managed transaction, so a refused posting really rolls back
 * the bank event as well.
 */
@DisplayName("Customer receipts and refunds in settlements")
class CustomerReceiptSettlementIntegrationTest extends BaseIntegrationTest {

    private static final String SALES_INVOICE = SettlementDocumentTypes.SALES_INVOICE;
    private static final String BANK_RECEIPT = SettlementDocumentTypes.BANK_RECEIPT;

    @Autowired private BankReceiptService receiptService;
    @Autowired private BankReceiptRepository receiptRepository;
    @Autowired private BankPaymentService paymentService;
    @Autowired private BankAccountBalanceService balanceService;
    @Autowired private SettlementService settlementService;
    @Autowired private SettlementQueryService settlementQueryService;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataFactoryBanking factoryBanking;
    @Autowired private TestDataCleanerCore cleanerCore;
    @Autowired private TestDataCleanerBanking cleanerBanking;

    private Organization organization;
    private Counterparty customer;
    private Contract customerContract;
    private Contract supplierContract;
    private Currency currency;
    private BankAccount account;

    @BeforeEach
    void setUp() {
        cleanerBanking.cleanAll();
        cleanerCore.cleanAll();
        Country country = factoryCore.createUkraine();
        currency = factoryCore.createUAH();
        organization = factoryCore.createDefaultOrganization(country);
        customer = factoryCore.createCustomerCounterparty();
        customerContract = factoryCore.createCustomerContract(organization, customer);
        supplierContract = factoryCore.createSupplierContract(organization, customer);
        Bank bank = factoryBanking.createPrivatBank(country);
        account = factoryBanking.createOrganizationBankAccount(bank, currency, organization);
    }

    @AfterEach
    void tearDown() {
        cleanerBanking.cleanAll();
        cleanerCore.cleanAll();
    }

    @Test
    @DisplayName("A customer payment settles the oldest unpaid sales invoice")
    void customerPaymentSettlesOldestInvoice() {
        salesInvoice(1, "1000.00", 30);
        salesInvoice(2, "500.00", 10);

        post(receipt(ReceiptType.CUSTOMER_PAYMENT, "700.00"));

        assertThat(openItems()).extracting(OpenItemResponse::documentType, OpenItemResponse::documentId,
                        item -> item.openAmount().toPlainString())
                .containsExactly(tuple(SALES_INVOICE, 1L, "-800.0000"));
        assertThat(receivable().balance()).isEqualByComparingTo("800.00");
    }

    @Test
    @DisplayName("Explicit allocations settle exactly the listed sales invoices and are returned with the receipt")
    void explicitAllocationIsStoredAndApplied() {
        salesInvoice(1, "1000.00", 10);
        salesInvoice(2, "500.00", 30);

        BankReceiptResponseDto created = receipt(ReceiptType.CUSTOMER_PAYMENT, "300.00",
                new SalesInvoiceAllocationDto(2L, new BigDecimal("300.00")));
        post(created);

        assertThat(receiptService.findById(created.getId()).getAllocations())
                .containsExactly(new SalesInvoiceAllocationDto(2L, new BigDecimal("300.00")));
        assertThat(openItems()).extracting(OpenItemResponse::documentId, item -> item.openAmount().toPlainString())
                .containsExactly(tuple(1L, "-1000.0000"), tuple(2L, "-200.0000"));
    }

    @Test
    @DisplayName("What a payment does not settle stays as the customer's advance and the next invoice uses it")
    void remainderBecomesAdvanceAndNextInvoiceConsumesIt() {
        salesInvoice(1, "400.00", 10);

        BankReceiptResponseDto payment = receipt(ReceiptType.CUSTOMER_PAYMENT, "1000.00");
        post(payment);

        assertThat(openItems()).extracting(OpenItemResponse::documentType, OpenItemResponse::documentId,
                        item -> item.openAmount().toPlainString())
                .containsExactly(tuple(BANK_RECEIPT, payment.getId(), "600.0000"));
        assertThat(receivable().balance()).isEqualByComparingTo("-600.00");

        salesInvoice(2, "250.00", 10);

        assertThat(receivable().balance()).isEqualByComparingTo("-350.00");
    }

    @Test
    @DisplayName("A customer refund returns the unused advance and takes the money from the bank")
    void customerRefundClosesAdvance() {
        post(receipt(ReceiptType.CUSTOMER_PAYMENT, "1000.00"));

        paymentService.post(paymentService.create(refund("1000.00")).getId());

        assertThat(openItems()).isEmpty();
        assertThat(bankBalance()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("A customer refund above the unused advances is refused and leaves the bank untouched")
    void refundAboveAdvanceIsRefused() {
        post(receipt(ReceiptType.CUSTOMER_PAYMENT, "300.00"));
        Long refundId = paymentService.create(refund("200.00")).getId();
        post(receipt(ReceiptType.OTHER_INCOME, "500.00"));
        salesInvoice(1, "250.00", 10);

        assertThatThrownBy(() -> paymentService.post(refundId))
                .isInstanceOf(SettlementConflictException.class)
                .hasMessageContaining("unused prepayments under this contract are 50");
        assertThat(bankBalance()).isEqualByComparingTo("800.00");
    }

    @Test
    @DisplayName("Unposting a receipt reverses its settlements; a settled sales invoice waits for it")
    void unpostReversesSettlements() {
        salesInvoice(1, "1000.00", 10);
        BankReceiptResponseDto payment = receipt(ReceiptType.CUSTOMER_PAYMENT, "400.00");
        post(payment);

        assertThatThrownBy(() -> settlementService.reverse(new DocumentRef(SALES_INVOICE, 1L)))
                .isInstanceOf(SettlementConflictException.class);

        receiptService.unpost(payment.getId());

        assertThat(receivable().balance()).isEqualByComparingTo("1000.00");
    }

    @Test
    @DisplayName("Customer payments and refunds need a CUSTOMER contract")
    void customerContractIsRequired() {
        BankReceiptRequestDto withSupplierContract = receiptRequest(ReceiptType.CUSTOMER_PAYMENT, "100.00");
        withSupplierContract.setContractId(supplierContract.getId());
        assertThatThrownBy(() -> receiptService.create(withSupplierContract))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("CUSTOMER is required");

        BankPaymentRequestDto refundWithoutContract = refund("100.00");
        refundWithoutContract.setContractId(null);
        assertThatThrownBy(() -> paymentService.create(refundWithoutContract))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("CUSTOMER contract is required");
    }

    @Test
    @DisplayName("A customer payment drafted before it needed a contract is refused on posting")
    void legacyDraftWithoutContractIsRefused() {
        BankReceipt legacy = factoryBanking.createBankReceipt(account, customer, currency, organization,
                new BigDecimal("100.00"));
        legacy.setReceiptType(ReceiptType.CUSTOMER_PAYMENT);
        receiptRepository.save(legacy);

        assertThatThrownBy(() -> receiptService.post(legacy.getId()))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("edit the draft and choose one");
    }

    @Test
    @DisplayName("Allocations are validated when the draft is saved")
    void allocationsAreValidatedOnSave() {
        assertThatThrownBy(() -> receipt(ReceiptType.OTHER_INCOME, "100.00",
                new SalesInvoiceAllocationDto(1L, BigDecimal.TEN)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("only allowed on customer payments");
        assertThatThrownBy(() -> receipt(ReceiptType.CUSTOMER_PAYMENT, "100.00",
                new SalesInvoiceAllocationDto(1L, BigDecimal.TEN), new SalesInvoiceAllocationDto(1L, BigDecimal.ONE)))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("only once per receipt");
        assertThatThrownBy(() -> receipt(ReceiptType.CUSTOMER_PAYMENT, "100.00",
                new SalesInvoiceAllocationDto(1L, new BigDecimal("80.00")),
                new SalesInvoiceAllocationDto(2L, new BigDecimal("30.00"))))
                .isInstanceOf(ValidationException.class)
                .hasMessageContaining("exceed the receipt amount");
    }

    private BankReceiptResponseDto receipt(ReceiptType type, String amount, SalesInvoiceAllocationDto... allocations) {
        BankReceiptRequestDto request = receiptRequest(type, amount);
        request.setAllocations(List.of(allocations));
        return receiptService.create(request);
    }

    private BankReceiptRequestDto receiptRequest(ReceiptType type, String amount) {
        BankReceiptRequestDto request = new BankReceiptRequestDto();
        request.setAccountId(account.getId());
        request.setCounterpartyId(customer.getId());
        request.setContractId(type.writesSettlements() ? customerContract.getId() : null);
        request.setCurrencyId(currency.getId());
        request.setOrganizationId(organization.getId());
        request.setTransactionDateTime(LocalDateTime.now().minusHours(1));
        request.setReceiptType(type);
        request.setAmount(new BigDecimal(amount));
        request.setDescription("Receipt");
        return request;
    }

    private BankPaymentRequestDto refund(String amount) {
        BankPaymentRequestDto request = new BankPaymentRequestDto();
        request.setAccountId(account.getId());
        request.setCounterpartyId(customer.getId());
        request.setContractId(customerContract.getId());
        request.setCurrencyId(currency.getId());
        request.setOrganizationId(organization.getId());
        request.setTransactionDateTime(LocalDateTime.now().minusMinutes(1));
        request.setPaymentType(PaymentType.CUSTOMER_REFUND);
        request.setAmount(new BigDecimal(amount));
        request.setDescription("Advance returned");
        return request;
    }

    private void post(BankReceiptResponseDto receipt) {
        receiptService.post(receipt.getId());
    }

    private void salesInvoice(long id, String amount, int dueInDays) {
        settlementService.postInvoice(new SettlementKey(organization.getId(), customer.getId(),
                        customerContract.getId(), currency.getId()),
                new DocumentRef(SALES_INVOICE, id), LocalDateTime.now().minusDays(1),
                LocalDate.now().plusDays(dueInDays), new BigDecimal(amount));
    }

    private BigDecimal bankBalance() {
        return balanceService.calculateBalance(account.getId(), LocalDateTime.now().plusDays(1));
    }

    private List<OpenItemResponse> openItems() {
        return settlementQueryService.getOpenItems(customer.getId(), null);
    }

    private CounterpartyReceivable receivable() {
        return settlementQueryService.getReceivables(null).getFirst();
    }
}
