package com.tarasantoniuk.finance.sales.salesinvoice.service;

import com.tarasantoniuk.finance.common.BaseIntegrationTest;
import com.tarasantoniuk.finance.core.common.TestDataCleanerCore;
import com.tarasantoniuk.finance.core.common.TestDataFactoryCore;
import com.tarasantoniuk.finance.core.contract.entity.Contract;
import com.tarasantoniuk.finance.core.counterparty.entity.Counterparty;
import com.tarasantoniuk.finance.core.currency.entity.Currency;
import com.tarasantoniuk.finance.core.item.entity.Item;
import com.tarasantoniuk.finance.core.item.enums.ItemType;
import com.tarasantoniuk.finance.core.item.enums.VatCategory;
import com.tarasantoniuk.finance.core.item.repository.ItemRepository;
import com.tarasantoniuk.finance.core.organization.entity.Organization;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import static org.assertj.core.api.Assertions.assertThat;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceLineRequest;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceRequest;
import com.tarasantoniuk.finance.sales.salesinvoice.dto.SalesInvoiceResponse;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Numbers come from a counter row locked by the posting transaction: concurrent postings get distinct
 * consecutive numbers, and a rolled-back posting gives its number back.
 */
@DisplayName("Sales invoice numbering under concurrency and rollback")
class SalesInvoiceNumberingIntegrationTest extends BaseIntegrationTest {

    private static final int REPETITIONS = 5;
    private static final long TIMEOUT_SECONDS = 30;
    private static final int YEAR = 2026;

    @Autowired private SalesInvoiceService invoiceService;
    @Autowired private SalesInvoiceNumberGenerator numberGenerator;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private ItemRepository itemRepository;
    @Autowired private TestDataFactoryCore factoryCore;
    @Autowired private TestDataCleanerCore cleanerCore;

    private Organization organization;
    private Long firstId;
    private Long secondId;

    @BeforeEach
    void setUp() {
        cleanerCore.cleanAll();
        Currency currency = factoryCore.createUAH();
        organization = factoryCore.createDefaultOrganization(factoryCore.createUkraine());
        Counterparty customer = factoryCore.createCustomerCounterparty();
        Contract contract = factoryCore.createCustomerContract(organization, customer);
        Item item = new Item();
        item.setCode("CONS-H");
        item.setName("Consulting");
        item.setType(ItemType.SERVICE);
        item.setUnitCode("HUR");
        item.setVatCategory(VatCategory.S);
        item.setVatRate(new BigDecimal("20.00"));
        itemRepository.save(item);

        SalesInvoiceRequest request = new SalesInvoiceRequest(organization.getId(), customer.getId(),
                contract.getId(), LocalDate.of(YEAR, 11, 20), null, null, currency.getId(), null, null, null,
                List.of(new SalesInvoiceLineRequest(item.getId(), null, BigDecimal.ONE, null,
                        new BigDecimal("100.00"), null, null)));
        firstId = invoiceService.create(request).id();
        secondId = invoiceService.create(request).id();
    }

    @AfterEach
    void tearDown() {
        cleanerCore.cleanAll();
    }

    @RepeatedTest(REPETITIONS)
    void concurrentPostsGetConsecutiveNumbers() throws Exception {
        List<String> numbers = new CopyOnWriteArrayList<>();

        List<Throwable> failures = runTogether(
                () -> numbers.add(invoiceService.post(firstId).number()),
                () -> numbers.add(invoiceService.post(secondId).number()));

        assertThat(failures).isEmpty();
        assertThat(numbers).containsExactlyInAnyOrder("SI-2026-00001", "SI-2026-00002");
    }

    @Test
    void rolledBackNumberIsIssuedAgain() {
        String discarded = transactionTemplate.execute(status -> {
            status.setRollbackOnly();
            return numberGenerator.next(organization.getId(), YEAR);
        });

        SalesInvoiceResponse posted = invoiceService.post(firstId);

        assertThat(discarded).isEqualTo("SI-2026-00001");
        assertThat(posted.number()).isEqualTo("SI-2026-00001");
    }

    private static List<Throwable> runTogether(Runnable first, Runnable second) throws Exception {
        Authentication caller = SecurityContextHolder.getContext().getAuthentication();
        CyclicBarrier start = new CyclicBarrier(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            List<Future<?>> futures = List.of(
                    executor.submit(() -> asCaller(caller, start, first)),
                    executor.submit(() -> asCaller(caller, start, second)));
            List<Throwable> failures = new ArrayList<>();
            for (Future<?> future : futures) {
                try {
                    future.get(TIMEOUT_SECONDS, TimeUnit.SECONDS);
                } catch (ExecutionException e) {
                    failures.add(e.getCause());
                }
            }
            return failures;
        } finally {
            executor.shutdownNow();
        }
    }

    private static Void asCaller(Authentication caller, CyclicBarrier start, Runnable call) throws Exception {
        SecurityContextHolder.getContext().setAuthentication(caller);
        try {
            start.await();
            call.run();
            return null;
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
