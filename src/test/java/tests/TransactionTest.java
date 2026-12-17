package tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Month;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.banking.model.Transaction;

@ExtendWith(MockitoExtension.class)
class TransactionTest {

    @Mock
    private Transaction mockedTransaction;

    @InjectMocks
    private Transaction transaction;

    private AutoCloseable mocks;

    @BeforeAll
    static void beforeAll() {
        // Executed once before the test class.
    }

    @BeforeEach
    void setUp() {
        mocks = org.mockito.MockitoAnnotations.openMocks(this);
        transaction = new Transaction();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (mocks != null) {
            mocks.close();
        }
    }

    @AfterAll
    static void afterAll() {
        // Executed once after the test class.
    }

    @Test
    void noArgumentConstructorShouldInitializeFieldsToDefaults() {
        assertEquals(0, transaction.getTransactionId());
        assertEquals(0L, transaction.getAccountNumber());
        assertNull(transaction.getTransactionType());
        assertEquals(0.0d, transaction.getAmount());
        assertNull(transaction.getEntryType());
        assertNull(transaction.getTransactionReference());
        assertNull(transaction.getTransactionDate());
    }

    @ParameterizedTest
    @MethodSource("constructorArguments")
    void parameterizedConstructorShouldAssignEveryField(
            long accountNumber,
            String transactionType,
            double amount,
            String entryType,
            String reference,
            LocalDateTime date) {

        Transaction constructed = new Transaction(
            accountNumber,
            transactionType,
            amount,
            entryType,
            reference,
            date
        );

        assertEquals(accountNumber, constructed.getAccountNumber());
        assertEquals(transactionType, constructed.getTransactionType());
        assertEquals(amount, constructed.getAmount());
        assertEquals(entryType, constructed.getEntryType());
        assertEquals(reference, constructed.getTransactionReference());
        assertEquals(date, constructed.getTransactionDate());
    }

    static Stream<Arguments> constructorArguments() {
        return Stream.of(
            Arguments.of(
                1000000001L,
                "DEPOSIT",
                250.50d,
                "CREDIT",
                "TXN-D-" + UUID.randomUUID(),
                LocalDateTime.of(2026, Month.DECEMBER, 14, 10, 30)
            ),
            Arguments.of(
                999999999999999999L,
                "WITHDRAWAL",
                1.0d,
                "DEBIT",
                "TXN-W-" + UUID.randomUUID(),
                LocalDateTime.of(1900, 1, 1, 0, 0)
            ),
            Arguments.of(
                0L,
                "TRANSFER",
                0.0d,
                "CREDIT",
                "TXN-TFR-" + UUID.randomUUID(),
                LocalDateTime.MIN
            ),
            Arguments.of(
                -1L,
                "",
                Double.MAX_VALUE,
                "",
                "",
                LocalDateTime.MAX
            )
        );
    }

    @ParameterizedTest
    @MethodSource("nullConstructorArguments")
    void constructorShouldPreserveNullValues(
            String transactionType,
            String entryType,
            String reference,
            LocalDateTime date) {

        Transaction constructed = new Transaction(
            123456789L,
            transactionType,
            100.0d,
            entryType,
            reference,
            date
        );

        assertEquals(transactionType, constructed.getTransactionType());
        assertEquals(entryType, constructed.getEntryType());
        assertEquals(reference, constructed.getTransactionReference());
        assertEquals(date, constructed.getTransactionDate());
    }

    static Stream<Arguments> nullConstructorArguments() {
        return Stream.of(
            Arguments.of(null, null, null, null),
            Arguments.of(null, "CREDIT", "TXN-D-" + UUID.randomUUID(), LocalDateTime.now()),
            Arguments.of("DEPOSIT", null, null, null),
            Arguments.of("TRANSFER", "DEBIT", null, null)
        );
    }

    @ParameterizedTest
    @ValueSource(ints = {
        Integer.MIN_VALUE,
        -1,
        0,
        1,
        100,
        Integer.MAX_VALUE
    })
    void transactionIdSetterShouldStoreBoundaryAndOrdinaryValues(int transactionId) {
        transaction.setTransactionId(transactionId);
        assertEquals(transactionId, transaction.getTransactionId());
    }

    @ParameterizedTest
    @ValueSource(longs = {
        Long.MIN_VALUE,
        -1L,
        0L,
        1L,
        1000000001L,
        999999999999999999L,
        Long.MAX_VALUE
    })
    void accountNumberSetterShouldStoreBoundaryAndOrdinaryValues(long accountNumber) {
        transaction.setAccountNumber(accountNumber);
        assertEquals(accountNumber, transaction.getAccountNumber());
    }

    @ParameterizedTest
    @ValueSource(doubles = {
        Double.MIN_VALUE,
        -1.0d,
        -0.01d,
        -0.0d,
        0.0d,
        0.01d,
        1.0d,
        999999999.99d,
        Double.MAX_VALUE
    })
    void amountSetterShouldStoreBoundaryAndOrdinaryValues(double amount) {
        transaction.setAmount(amount);
        assertEquals(amount, transaction.getAmount());
    }

    @Test
    void amountSetterShouldRejectNoSpecialValuesOnlyByDoubleSemantics() {
        transaction.setAmount(Double.NaN);
        assertEquals(Double.NaN, transaction.getAmount());

        transaction.setAmount(Double.POSITIVE_INFINITY);
        assertEquals(Double.POSITIVE_INFINITY, transaction.getAmount());

        transaction.setAmount(Double.NEGATIVE_INFINITY);
        assertEquals(Double.NEGATIVE_INFINITY, transaction.getAmount());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DEPOSIT", "WITHDRAWAL", "TRANSFER"})
    void transactionTypeSetterShouldAcceptValidTransactionTypes(String transactionType) {
        transaction.setTransactionType(transactionType);
        assertEquals(transactionType, transaction.getTransactionType());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "deposit", "WITHDRAW", "TFR", "UNKNOWN", "DEPOSIT "})
    void transactionTypeSetterShouldStoreUnrestrictedOrNullInput(String transactionType) {
        transaction.setTransactionType(transactionType);
        assertEquals(transactionType, transaction.getTransactionType());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CREDIT", "DEBIT"})
    void entryTypeSetterShouldAcceptValidEntryTypes(String entryType) {
        transaction.setEntryType(entryType);
        assertEquals(entryType, transaction.getEntryType());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "credit", "debit", "ADD", "WITHDRAW", "CREDIT "})
    void entryTypeSetterShouldStoreUnrestrictedOrNullInput(String entryType) {
        transaction.setEntryType(entryType);
        assertEquals(entryType, transaction.getEntryType());
    }

    @ParameterizedTest
    @MethodSource("validTransactionReferences")
    void validTransactionReferencesShouldBeStored(
            String transactionType,
            String transactionReference) {

        transaction.setTransactionType(transactionType);
        transaction.setTransactionReference(transactionReference);

        assertEquals(transactionType, transaction.getTransactionType());
        assertEquals(transactionReference, transaction.getTransactionReference());
    }

    static Stream<Arguments> validTransactionReferences() {
        return Stream.of(
            Arguments.of("DEPOSIT", "TXN-D-" + UUID.randomUUID()),
            Arguments.of("WITHDRAWAL", "TXN-W-" + UUID.randomUUID()),
            Arguments.of("TRANSFER", "TXN-TFR-" + UUID.randomUUID())
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        " ",
        "TXN-D-invalid",
        "TXN-X-" + "123e4567-e89b-12d3-a456-426614174000",
        "TXN-W-" + "1234",
        "TXN-TFR",
        "txn-d-" + "123e4567-e89b-12d3-a456-426614174000"
    })
    void transactionReferenceSetterShouldStoreUnrestrictedOrNullInput(String reference) {
        transaction.setTransactionReference(reference);
        assertEquals(reference, transaction.getTransactionReference());
    }

    @ParameterizedTest
    @MethodSource("transactionDates")
    void transactionDateSetterShouldStoreBoundaryAndOrdinaryDates(LocalDateTime date) {
        transaction.setTransactionDate(date);
        assertEquals(date, transaction.getTransactionDate());
    }

    static Stream<Arguments> transactionDates() {
        return Stream.of(
            Arguments.of(LocalDateTime.MIN),
            Arguments.of(LocalDateTime.of(1970, 1, 1, 0, 0)),
            Arguments.of(LocalDateTime.of(2024, 2, 29, 23, 59, 59)),
            Arguments.of(LocalDateTime.now()),
            Arguments.of(LocalDateTime.MAX),
            Arguments.of(LocalDateTime.ofEpochSecond(0L, 0, ZoneOffset.UTC))
        );
    }

    @Test
    void transactionDateSetterShouldAllowNull() {
        transaction.setTransactionDate(null);
        assertNull(transaction.getTransactionDate());
    }

    @Test
    void settersShouldReplacePreviouslyStoredValues() {
        transaction.setTransactionId(1);
        transaction.setAccountNumber(1001L);
        transaction.setTransactionType("DEPOSIT");
        transaction.setAmount(25.50d);
        transaction.setEntryType("CREDIT");
        transaction.setTransactionReference("TXN-D-" + UUID.randomUUID());
        transaction.setTransactionDate(LocalDateTime.of(2026, 1, 1, 9, 30));

        transaction.setTransactionId(2);
        transaction.setAccountNumber(1002L);
        transaction.setTransactionType("WITHDRAWAL");
        transaction.setAmount(-100.75d);
        transaction.setEntryType("DEBIT");
        transaction.setTransactionReference("TXN-W-" + UUID.randomUUID());
        transaction.setTransactionDate(LocalDateTime.of(2026, 2, 28, 18, 45));

        assertEquals(2, transaction.getTransactionId());
        assertEquals(1002L, transaction.getAccountNumber());
        assertEquals("WITHDRAWAL", transaction.getTransactionType());
        assertEquals(-100.75d, transaction.getAmount());
        assertEquals("DEBIT", transaction.getEntryType());
        assertEquals("TXN-W-", transaction.getTransactionReference().substring(0, 6));
        assertEquals(
            LocalDateTime.of(2026, 2, 28, 18, 45),
            transaction.getTransactionDate()
        );
    }

    @Test
    void settersShouldAllowAllStringFieldsToBeNull() {
        transaction.setTransactionType(null);
        transaction.setEntryType(null);
        transaction.setTransactionReference(null);

        assertNull(transaction.getTransactionType());
        assertNull(transaction.getEntryType());
        assertNull(transaction.getTransactionReference());
    }

    @Test
    void toStringShouldIncludeEveryRenderedField() {
        LocalDateTime date = LocalDateTime.of(2026, 12, 14, 10, 30, 45);

        transaction.setTransactionId(42);
        transaction.setAccountNumber(123456789L);
        transaction.setTransactionType("DEPOSIT");
        transaction.setAmount(250.50d);
        transaction.setEntryType("CREDIT");
        transaction.setTransactionReference("TXN-D-" + "123e4567-e89b-12d3-a456-426614174000");
        transaction.setTransactionDate(date);

        assertEquals(
            "Transaction 42: [Account Number: 123456789, Type: DEPOSIT, Amount: 250.5, "
                + "Date: " + date
                + ", Transaction Reference: TXN-D-123e4567-e89b-12d3-a456-426614174000]",
            transaction.toString()
        );
    }

    @Test
    void toStringShouldRepresentDefaultValues() {
        assertEquals(
            "Transaction 0: [Account Number: 0, Type: null, Amount: 0.0, "
                + "Date: null, Transaction Reference: null]",
            transaction.toString()
        );
    }

    @Test
    void toStringShouldRenderNegativeAndMaximumValues() {
        LocalDateTime date = LocalDateTime.MAX;

        transaction.setTransactionId(Integer.MAX_VALUE);
        transaction.setAccountNumber(Long.MAX_VALUE);
        transaction.setTransactionType("TRANSFER");
        transaction.setAmount(Double.MAX_VALUE);
        transaction.setEntryType("DEBIT");
        transaction.setTransactionReference("");
        transaction.setTransactionDate(date);

        assertEquals(
            "Transaction " + Integer.MAX_VALUE
                + ": [Account Number: " + Long.MAX_VALUE
                + ", Type: TRANSFER, Amount: " + Double.MAX_VALUE
                + ", Date: " + date
                + ", Transaction Reference: ]",
            transaction.toString()
        );
    }

    @Test
    void mockitoShouldVerifyAllTransactionSetterCalls() {
        LocalDateTime date = LocalDateTime.now();

        mockedTransaction.setTransactionId(7);
        mockedTransaction.setAccountNumber(987654321L);
        mockedTransaction.setTransactionType("TRANSFER");
        mockedTransaction.setAmount(150.75d);
        mockedTransaction.setEntryType("DEBIT");
        mockedTransaction.setTransactionReference("TXN-TFR-" + UUID.randomUUID());
        mockedTransaction.setTransactionDate(date);

        verify(mockedTransaction).setTransactionId(7);
        verify(mockedTransaction).setAccountNumber(987654321L);
        verify(mockedTransaction).setTransactionType("TRANSFER");
        verify(mockedTransaction).setAmount(150.75d);
        verify(mockedTransaction).setEntryType("DEBIT");
        verify(mockedTransaction).setTransactionReference(
            org.mockito.ArgumentMatchers.startsWith("TXN-TFR-")
        );
        verify(mockedTransaction).setTransactionDate(date);
    }

    @Test
    void mockitoShouldConfigureAndReadMockValues() {
        LocalDateTime date = LocalDate.of(2026, 12, 14).atStartOfDay();

        when(mockedTransaction.getTransactionId()).thenReturn(7);
        when(mockedTransaction.getAccountNumber()).thenReturn(987654321L);
        when(mockedTransaction.getTransactionType()).thenReturn("WITHDRAWAL");
        when(mockedTransaction.getAmount()).thenReturn(75.25d);
        when(mockedTransaction.getEntryType()).thenReturn("DEBIT");
        when(mockedTransaction.getTransactionReference())
            .thenReturn("TXN-W-123e4567-e89b-12d3-a456-426614174000");
        when(mockedTransaction.getTransactionDate()).thenReturn(date);

        assertEquals(7, mockedTransaction.getTransactionId());
        assertEquals(987654321L, mockedTransaction.getAccountNumber());
        assertEquals("WITHDRAWAL", mockedTransaction.getTransactionType());
        assertEquals(75.25d, mockedTransaction.getAmount());
        assertEquals("DEBIT", mockedTransaction.getEntryType());
        assertEquals(
            "TXN-W-123e4567-e89b-12d3-a456-426614174000",
            mockedTransaction.getTransactionReference()
        );
        assertEquals(date, mockedTransaction.getTransactionDate());
    }

    @Test
    void mockedToStringShouldReturnConfiguredRepresentation() {
        when(mockedTransaction.toString()).thenReturn(
            "Transaction 7: [Account Number: 987654321, Type: WITHDRAWAL, "
                + "Amount: 75.25, Date: 2026-12-14T00:00, "
                + "Transaction Reference: TXN-W-123]"
        );

        assertEquals(
            "Transaction 7: [Account Number: 987654321, Type: WITHDRAWAL, "
                + "Amount: 75.25, Date: 2026-12-14T00:00, "
                + "Transaction Reference: TXN-W-123]",
            mockedTransaction.toString()
        );
    }
}
