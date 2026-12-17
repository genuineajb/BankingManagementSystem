package tests;

import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import com.banking.model.Transaction;

import java.time.LocalDateTime;
import java.time.Month;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for {@link Transaction}.
 *
 * NOTE: Transaction performs NO validation (no null checks, no range checks, no format checks).
 * These tests therefore document the CURRENT behaviour: every value, valid or not, is stored verbatim.
 * If validation is added later, the "accepts invalid ..." tests should be changed to assertThrows(...).
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Transaction model tests")
class TransactionTest {

    // ---------- shared, class-level fixtures ----------
    private static final String UUID_REGEX =
            "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static Pattern referencePattern;
    private static LocalDateTime fixedDate;

    // ---------- Mockito fixtures ----------
    @Mock
    private LocalDateTime mockDate;                 // final class: requires inline mock maker (default in Mockito 5)

    @InjectMocks
    private Transaction transaction = new Transaction();   // property injection: mockDate -> transactionDate

    @Spy
    private Transaction spyTransaction = new Transaction();

    // ---------- lifecycle ----------
    @BeforeAll
    static void beforeAll() {
        referencePattern = Pattern.compile("^TXN-(D|W|TFR)-" + UUID_REGEX + "$");
        fixedDate = LocalDateTime.of(2024, Month.MARCH, 15, 10, 30, 45);
    }

    @AfterAll
    static void afterAll() {
        referencePattern = null;
        fixedDate = null;
    }

    @BeforeEach
    void setUp() {
        // Fresh mocks/injections are created by MockitoExtension before this runs.
        // Reset the injected transaction to a known state so tests start predictably.
        transaction.setTransactionId(0);
        transaction.setAccountNumber(0L);
        transaction.setTransactionType(null);
        transaction.setAmount(0.0);
        transaction.setEntryType(null);
        transaction.setTransactionReference(null);
        transaction.setTransactionDate(null);
    }

    @AfterEach
    void tearDown() {
        transaction = null;
        spyTransaction = null;
    }

    // ---------- helpers ----------
    private static String reference(String prefix) {
        return "TXN-" + prefix + "-" + UUID.randomUUID();
    }

    private static Transaction fullTransaction() {
        return new Transaction(1234567890L, "DEPOSIT", 250.75, "CREDIT", reference("D"), fixedDate);
    }

    // =====================================================================
    // Constructors
    // =====================================================================
    @Nested
    @DisplayName("Constructors")
    class ConstructorTests {

        @Test
        @DisplayName("Default constructor leaves every field at its Java default")
        void defaultConstructor_setsJavaDefaults() {
            Transaction t = new Transaction();
            assertAll(
                    () -> assertEquals(0, t.getTransactionId()),
                    () -> assertEquals(0L, t.getAccountNumber()),
                    () -> assertNull(t.getTransactionType()),
                    () -> assertEquals(0.0, t.getAmount()),
                    () -> assertNull(t.getEntryType()),
                    () -> assertNull(t.getTransactionReference()),
                    () -> assertNull(t.getTransactionDate())
            );
        }

        @Test
        @DisplayName("Parameterized constructor assigns every supplied field")
        void parameterizedConstructor_assignsAllFields() {
            String ref = reference("D");
            Transaction t = new Transaction(1234567890L, "DEPOSIT", 250.75, "CREDIT", ref, fixedDate);
            assertAll(
                    () -> assertEquals(1234567890L, t.getAccountNumber()),
                    () -> assertEquals("DEPOSIT", t.getTransactionType()),
                    () -> assertEquals(250.75, t.getAmount()),
                    () -> assertEquals("CREDIT", t.getEntryType()),
                    () -> assertEquals(ref, t.getTransactionReference()),
                    () -> assertEquals(fixedDate, t.getTransactionDate())
            );
        }

        @Test
        @DisplayName("Parameterized constructor does not set transactionId (DB assigns it)")
        void parameterizedConstructor_leavesIdAtZero() {
            assertEquals(0, fullTransaction().getTransactionId());
        }

        @Test
        @DisplayName("Parameterized constructor accepts all-null / zero arguments")
        void parameterizedConstructor_acceptsNullsAndZeros() {
            Transaction t = new Transaction(0L, null, 0.0, null, null, null);
            assertAll(
                    () -> assertEquals(0L, t.getAccountNumber()),
                    () -> assertNull(t.getTransactionType()),
                    () -> assertEquals(0.0, t.getAmount()),
                    () -> assertNull(t.getEntryType()),
                    () -> assertNull(t.getTransactionReference()),
                    () -> assertNull(t.getTransactionDate())
            );
        }

        @Test
        @DisplayName("Constructor stores the same LocalDateTime instance (no defensive copy needed - immutable)")
        void parameterizedConstructor_storesSameDateInstance() {
            Transaction t = new Transaction(1L, "DEPOSIT", 1.0, "CREDIT", reference("D"), fixedDate);
            assertSame(fixedDate, t.getTransactionDate());
        }

        @Test
        @DisplayName("Constructor stores the same String reference instance")
        void parameterizedConstructor_storesSameStringInstance() {
            String ref = reference("W");
            Transaction t = new Transaction(1L, "WITHDRAWAL", 1.0, "DEBIT", ref, fixedDate);
            assertSame(ref, t.getTransactionReference());
        }

        @Test
        @DisplayName("Two constructed objects are independent of each other")
        void constructedObjects_areIndependent() {
            Transaction a = fullTransaction();
            Transaction b = fullTransaction();
            a.setAmount(999.0);
            a.setEntryType("DEBIT");
            assertAll(
                    () -> assertEquals(250.75, b.getAmount()),
                    () -> assertEquals("CREDIT", b.getEntryType())
            );
        }
    }

    // =====================================================================
    // transactionId
    // =====================================================================
    @Nested
    @DisplayName("transactionId getter/setter")
    class TransactionIdTests {

        @ParameterizedTest(name = "id = {0}")
        @ValueSource(ints = {0, 1, -1, 42, 100_000, Integer.MAX_VALUE, Integer.MIN_VALUE})
        void setAndGet_roundTripsAnyInt(int id) {
            transaction.setTransactionId(id);
            assertEquals(id, transaction.getTransactionId());
        }

        @Test
        void setter_overwritesPreviousValue() {
            transaction.setTransactionId(5);
            transaction.setTransactionId(6);
            assertEquals(6, transaction.getTransactionId());
        }

        @Test
        void setter_doesNotAffectOtherFields() {
            transaction.setAccountNumber(77L);
            transaction.setAmount(10.5);
            transaction.setTransactionId(9);
            assertAll(
                    () -> assertEquals(77L, transaction.getAccountNumber()),
                    () -> assertEquals(10.5, transaction.getAmount())
            );
        }
    }

    // =====================================================================
    // accountNumber
    // =====================================================================
    @Nested
    @DisplayName("accountNumber getter/setter")
    class AccountNumberTests {

        @ParameterizedTest(name = "account = {0}")
        @ValueSource(longs = {0L, 1L, -1L, 1234567890L, 9_999_999_999L, Long.MAX_VALUE, Long.MIN_VALUE})
        void setAndGet_roundTripsAnyLong(long account) {
            transaction.setAccountNumber(account);
            assertEquals(account, transaction.getAccountNumber());
        }

        @Test
        void value_largerThanIntRange_isNotTruncated() {
            long beyondInt = (long) Integer.MAX_VALUE + 1;
            transaction.setAccountNumber(beyondInt);
            assertEquals(beyondInt, transaction.getAccountNumber());
        }

        @Test
        void setter_overwritesPreviousValue() {
            transaction.setAccountNumber(111L);
            transaction.setAccountNumber(222L);
            assertEquals(222L, transaction.getAccountNumber());
        }
    }

    // =====================================================================
    // transactionType
    // =====================================================================
    @Nested
    @DisplayName("transactionType getter/setter")
    class TransactionTypeTests {

        @ParameterizedTest(name = "type = {0}")
        @ValueSource(strings = {"DEPOSIT", "WITHDRAWAL", "TRANSFER"})
        void setAndGet_validTypes(String type) {
            transaction.setTransactionType(type);
            assertEquals(type, transaction.getTransactionType());
        }

        @ParameterizedTest(name = "accepts unvalidated value [{0}]")
        @NullAndEmptySource
        @ValueSource(strings = {" ", "   ", "\t", "\n", "deposit", "Withdrawal", "WITHDRAW",
                "REFUND", "DEPOSIT ", " DEPOSIT", "DEP\u00D3SIT", "\uD83D\uDCB0", "12345"})
        void setAndGet_storesInvalidValuesVerbatim(String type) {
            transaction.setTransactionType(type);
            assertEquals(type, transaction.getTransactionType());
        }

        @Test
        void value_isCaseSensitive() {
            transaction.setTransactionType("DEPOSIT");
            assertNotEquals("deposit", transaction.getTransactionType());
        }

        @Test
        void value_veryLongString_isStored() {
            String longType = "X".repeat(100_000);
            transaction.setTransactionType(longType);
            assertEquals(100_000, transaction.getTransactionType().length());
        }

        @Test
        void setter_canResetToNull() {
            transaction.setTransactionType("TRANSFER");
            transaction.setTransactionType(null);
            assertNull(transaction.getTransactionType());
        }
    }

    // =====================================================================
    // amount
    // =====================================================================
    @Nested
    @DisplayName("amount getter/setter")
    class AmountTests {

        @ParameterizedTest(name = "amount = {0}")
        @ValueSource(doubles = {0.0, 0.01, 0.1, 1.0, 100.0, 250.75, 99_999_999.99, 1e10,
                -0.01, -1.0, -250.75,
                Double.MAX_VALUE, Double.MIN_VALUE, -Double.MAX_VALUE,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN})
        void setAndGet_roundTripsAnyDouble(double amount) {
            transaction.setAmount(amount);
            assertEquals(amount, transaction.getAmount());
        }

        @Test
        void negativeZero_isPreservedAndDistinctFromPositiveZero() {
            transaction.setAmount(-0.0);
            assertEquals(Double.doubleToLongBits(-0.0), Double.doubleToLongBits(transaction.getAmount()));
            assertNotEquals(Double.doubleToLongBits(0.0), Double.doubleToLongBits(transaction.getAmount()));
        }

        @Test
        void nan_isNotEqualToItselfByPrimitiveComparison() {
            transaction.setAmount(Double.NaN);
            assertTrue(Double.isNaN(transaction.getAmount()));
        }

        @Test
        void floatingPointPrecision_isNotRoundedByTheModel() {
            transaction.setAmount(0.1 + 0.2);
            assertNotEquals(0.3, transaction.getAmount());                   // classic IEEE-754 artefact
            assertEquals(0.3, transaction.getAmount(), 1e-9);
        }

        @Test
        void moreThanTwoDecimalPlaces_areRetained() {
            transaction.setAmount(10.123456789);
            assertEquals(10.123456789, transaction.getAmount());
        }

        @Test
        void setter_overwritesPreviousValue() {
            transaction.setAmount(5.0);
            transaction.setAmount(7.5);
            assertEquals(7.5, transaction.getAmount());
        }
    }

    // =====================================================================
    // entryType
    // =====================================================================
    @Nested
    @DisplayName("entryType getter/setter")
    class EntryTypeTests {

        @ParameterizedTest(name = "entryType = {0}")
        @ValueSource(strings = {"CREDIT", "DEBIT"})
        void setAndGet_validEntryTypes(String entryType) {
            transaction.setEntryType(entryType);
            assertEquals(entryType, transaction.getEntryType());
        }

        @ParameterizedTest(name = "accepts unvalidated value [{0}]")
        @NullAndEmptySource
        @ValueSource(strings = {" ", "credit", "Debit", "CREDITS", "BOTH", "CREDIT ", "\t", "0"})
        void setAndGet_storesInvalidValuesVerbatim(String entryType) {
            transaction.setEntryType(entryType);
            assertEquals(entryType, transaction.getEntryType());
        }

        @Test
        void setter_canFlipBetweenCreditAndDebit() {
            transaction.setEntryType("CREDIT");
            transaction.setEntryType("DEBIT");
            assertEquals("DEBIT", transaction.getEntryType());
        }
    }

    // =====================================================================
    // transactionReference
    // =====================================================================
    @Nested
    @DisplayName("transactionReference getter/setter")
    class ReferenceTests {

        @ParameterizedTest(name = "prefix {0} builds a well-formed reference")
        @ValueSource(strings = {"D", "W", "TFR"})
        void wellFormedReferences_matchExpectedPattern_andAreStoredVerbatim(String prefix) {
            String ref = reference(prefix);
            transaction.setTransactionReference(ref);
            assertAll(
                    () -> assertEquals(ref, transaction.getTransactionReference()),
                    () -> assertTrue(referencePattern.matcher(transaction.getTransactionReference()).matches()),
                    () -> assertTrue(transaction.getTransactionReference().startsWith("TXN-" + prefix + "-"))
            );
        }

        @ParameterizedTest(name = "[{0}] does not match the documented format but is still stored")
        @ValueSource(strings = {"TXN-X-" + "00000000-0000-0000-0000-000000000000",
                "TXN-D-not-a-uuid", "TXN-D-", "TXN-", "TXN", "txn-d-00000000-0000-0000-0000-000000000000",
                "TXN-D-00000000-0000-0000-0000-00000000000G", " ", "random text"})
        void malformedReferences_areStoredVerbatim_andFailPatternCheck(String badRef) {
            transaction.setTransactionReference(badRef);
            assertAll(
                    () -> assertEquals(badRef, transaction.getTransactionReference()),
                    () -> assertFalse(referencePattern.matcher(transaction.getTransactionReference()).matches())
            );
        }

        @ParameterizedTest
        @NullAndEmptySource
        void nullAndEmptyReferences_areStored(String ref) {
            transaction.setTransactionReference(ref);
            assertEquals(ref, transaction.getTransactionReference());
        }

        @Test
        void freshUuids_produceUniqueReferences() {
            Set<String> refs = new HashSet<>();
            IntStream.range(0, 10_000).forEach(i -> refs.add(reference("D")));
            assertEquals(10_000, refs.size());
        }

        @Test
        void referenceLength_forEachPrefix() {
            // "TXN-" (4) + prefix + "-" (1) + UUID (36)
            assertAll(
                    () -> assertEquals(4 + 1 + 1 + 36, reference("D").length()),
                    () -> assertEquals(4 + 1 + 1 + 36, reference("W").length()),
                    () -> assertEquals(4 + 3 + 1 + 36, reference("TFR").length())
            );
        }

        @Test
        void transferPair_sharesReference_withOppositeEntryTypes() {
            String sharedRef = reference("TFR");
            Transaction debit = new Transaction(1001L, "TRANSFER", 500.0, "DEBIT", sharedRef, fixedDate);
            Transaction credit = new Transaction(2002L, "TRANSFER", 500.0, "CREDIT", sharedRef, fixedDate);
            assertAll(
                    () -> assertEquals(debit.getTransactionReference(), credit.getTransactionReference()),
                    () -> assertNotEquals(debit.getEntryType(), credit.getEntryType()),
                    () -> assertNotEquals(debit.getAccountNumber(), credit.getAccountNumber()),
                    () -> assertEquals(debit.getAmount(), credit.getAmount())
            );
        }
    }

    // =====================================================================
    // transactionDate (uses the mocked LocalDateTime injected by @InjectMocks)
    // =====================================================================
    @Nested
    @DisplayName("transactionDate getter/setter")
    class TransactionDateTests {

        @Test
        @DisplayName("@InjectMocks wires the mocked date into the object")
        void injectedMockDate_isReturnedByGetter() {
            // setUp() nulled the field, so re-assign the mock explicitly via setter
            transaction.setTransactionDate(mockDate);
            assertSame(mockDate, transaction.getTransactionDate());
        }

        @Test
        @DisplayName("Model never interacts with the date it stores")
        void setAndGet_doesNotInvokeAnythingOnTheDate() {
            transaction.setTransactionDate(mockDate);
            transaction.getTransactionDate();
            verifyNoInteractions(mockDate);
        }

        @Test
        void realDate_roundTrips() {
            transaction.setTransactionDate(fixedDate);
            assertEquals(fixedDate, transaction.getTransactionDate());
        }

        @Test
        void nullDate_isAccepted() {
            transaction.setTransactionDate(fixedDate);
            transaction.setTransactionDate(null);
            assertNull(transaction.getTransactionDate());
        }

        @ParameterizedTest(name = "date = {0}")
        @MethodSource("tests.TransactionTest#edgeCaseDates")
        void edgeCaseDates_roundTrip(LocalDateTime date) {
            transaction.setTransactionDate(date);
            assertEquals(date, transaction.getTransactionDate());
        }

        @Test
        void nanosecondPrecision_isPreserved() {
            LocalDateTime precise = LocalDateTime.of(2024, 1, 1, 0, 0, 0, 123_456_789);
            transaction.setTransactionDate(precise);
            assertEquals(123_456_789, transaction.getTransactionDate().getNano());
        }

        @Test
        void storedDate_isNotAffectedByLaterDerivedValues() {
            transaction.setTransactionDate(fixedDate);
            LocalDateTime later = transaction.getTransactionDate().plusDays(30);   // immutable: returns new instance
            assertAll(
                    () -> assertEquals(fixedDate, transaction.getTransactionDate()),
                    () -> assertTrue(later.isAfter(transaction.getTransactionDate()))
            );
        }

        @Test
        void orderingBetweenTransactions_canBeDerivedFromDates() {
            Transaction earlier = new Transaction(1L, "DEPOSIT", 1.0, "CREDIT", reference("D"), fixedDate);
            Transaction later = new Transaction(1L, "DEPOSIT", 1.0, "CREDIT", reference("D"), fixedDate.plusSeconds(1));
            assertTrue(earlier.getTransactionDate().isBefore(later.getTransactionDate()));
        }
    }

    static Stream<LocalDateTime> edgeCaseDates() {
        return Stream.of(
                LocalDateTime.MIN,
                LocalDateTime.MAX,
                LocalDateTime.of(1970, 1, 1, 0, 0),                    // epoch
                LocalDateTime.of(2000, 1, 1, 0, 0),                    // Y2K
                LocalDateTime.of(2024, 2, 29, 23, 59, 59),             // leap day
                LocalDateTime.of(2023, 12, 31, 23, 59, 59, 999_999_999),
                LocalDateTime.of(2024, 1, 1, 0, 0, 0),
                LocalDateTime.of(9999, 12, 31, 23, 59, 59),
                LocalDateTime.of(1900, 1, 1, 0, 0)
        );
    }

    // =====================================================================
    // toString
    // =====================================================================
    @Nested
    @DisplayName("toString")
    class ToStringTests {

        @Test
        void defaultObject_hasExactExpectedString() {
            assertEquals("Transaction 0: [Account Number: 0, Type: null, Amount: 0.0, Date: null, "
                            + "Entry Type: null, Transaction Reference: null]",
                    new Transaction().toString());
        }

        @Test
        void populatedObject_hasExactExpectedString() {
            Transaction t = new Transaction(1234567890L, "DEPOSIT", 250.75, "CREDIT",
                    "TXN-D-00000000-0000-0000-0000-000000000000", fixedDate);
            t.setTransactionId(7);
            assertEquals("Transaction 7: [Account Number: 1234567890, Type: DEPOSIT, Amount: 250.75, "
                            + "Date: 2024-03-15T10:30:45, Entry Type: CREDIT, "
                            + "Transaction Reference: TXN-D-00000000-0000-0000-0000-000000000000]",
                    t.toString());
        }

        @Test
        void containsEveryFieldValue() {
            String ref = reference("W");
            Transaction t = new Transaction(55L, "WITHDRAWAL", 12.5, "DEBIT", ref, fixedDate);
            t.setTransactionId(3);
            String s = t.toString();
            assertAll(
                    () -> assertTrue(s.contains("Transaction 3")),
                    () -> assertTrue(s.contains("Account Number: 55")),
                    () -> assertTrue(s.contains("Type: WITHDRAWAL")),
                    () -> assertTrue(s.contains("Amount: 12.5")),
                    () -> assertTrue(s.contains("Date: " + fixedDate)),
                    () -> assertTrue(s.contains("Entry Type: DEBIT")),
                    () -> assertTrue(s.contains("Transaction Reference: " + ref))
            );
        }

        @Test
        void fieldOrder_isIdAccountTypeAmountDateEntryReference() {
            String s = fullTransaction().toString();
            int account = s.indexOf("Account Number");
            int type = s.indexOf("Type:");
            int amount = s.indexOf("Amount:");
            int date = s.indexOf("Date:");
            int entry = s.indexOf("Entry Type:");
            int ref = s.indexOf("Transaction Reference:");
            assertTrue(account < type && type < amount && amount < date && date < entry && entry < ref);
        }

        @Test
        void usesStubbedMockDate_viaToString() {
            when(mockDate.toString()).thenReturn("MOCKED-DATE");
            transaction.setTransactionDate(mockDate);
            assertTrue(transaction.toString().contains("Date: MOCKED-DATE"));
        }

        @Test
        void largeAmount_usesScientificNotation() {
            transaction.setAmount(10_000_000.0);
            assertTrue(transaction.toString().contains("Amount: 1.0E7"));
        }

        @Test
        void specialDoubleValues_areRendered() {
            transaction.setAmount(Double.NaN);
            assertTrue(transaction.toString().contains("Amount: NaN"));
            transaction.setAmount(Double.POSITIVE_INFINITY);
            assertTrue(transaction.toString().contains("Amount: Infinity"));
            transaction.setAmount(Double.NEGATIVE_INFINITY);
            assertTrue(transaction.toString().contains("Amount: -Infinity"));
        }

        @Test
        void negativeValues_areRendered() {
            transaction.setTransactionId(-5);
            transaction.setAccountNumber(-10L);
            transaction.setAmount(-3.5);
            String s = transaction.toString();
            assertAll(
                    () -> assertTrue(s.startsWith("Transaction -5:")),
                    () -> assertTrue(s.contains("Account Number: -10")),
                    () -> assertTrue(s.contains("Amount: -3.5"))
            );
        }

        @Test
        void nullFields_renderAsLiteralNull_withoutThrowing() {
            Transaction t = new Transaction(1L, null, 1.0, null, null, null);
            assertDoesNotThrow(t::toString);
            String s = t.toString();
            assertAll(
                    () -> assertTrue(s.contains("Type: null")),
                    () -> assertTrue(s.contains("Entry Type: null")),
                    () -> assertTrue(s.contains("Transaction Reference: null")),
                    () -> assertTrue(s.contains("Date: null"))
            );
        }

        @Test
        void isNeverNull_andStartsWithClassLabel() {
            String s = new Transaction().toString();
            assertAll(
                    () -> assertNotNull(s),
                    () -> assertTrue(s.startsWith("Transaction ")),
                    () -> assertTrue(s.endsWith("]"))
            );
        }

        @Test
        void reflectsLaterMutations() {
            String before = transaction.toString();
            transaction.setAmount(42.0);
            assertNotEquals(before, transaction.toString());
        }

        @Test
        void isStable_acrossRepeatedCalls() {
            Transaction t = fullTransaction();
            assertEquals(t.toString(), t.toString());
        }

        @Test
        void specialCharactersInStrings_areNotEscaped() {
            transaction.setTransactionType("A]\n[B");
            assertTrue(transaction.toString().contains("Type: A]\n[B"));
        }
    }

    // =====================================================================
    // equals / hashCode (not overridden -> identity semantics)
    // =====================================================================
    @Nested
    @DisplayName("Object identity semantics")
    class IdentityTests {

        @Test
        void twoTransactionsWithIdenticalFields_areNotEqual_becauseEqualsIsNotOverridden() {
            String ref = reference("D");
            Transaction a = new Transaction(1L, "DEPOSIT", 10.0, "CREDIT", ref, fixedDate);
            Transaction b = new Transaction(1L, "DEPOSIT", 10.0, "CREDIT", ref, fixedDate);
            assertNotEquals(a, b);
        }

        @Test
        void sameInstance_isEqualToItself_andHashCodeIsStable() {
            Transaction a = fullTransaction();
            int hash = a.hashCode();
            a.setAmount(1.0);
            assertAll(
                    () -> assertEquals(a, a),
                    () -> assertEquals(hash, a.hashCode())
            );
        }

        @Test
        void notEqualToNullOrOtherTypes() {
            Transaction a = fullTransaction();
            assertAll(
                    () -> assertNotEquals(null, a),
                    () -> assertNotEquals("a string", a)
            );
        }

        @Test
        void identicalTransactions_areDistinctInHashSet() {
            Set<Transaction> set = new HashSet<>();
            set.add(new Transaction(1L, "DEPOSIT", 10.0, "CREDIT", "r", fixedDate));
            set.add(new Transaction(1L, "DEPOSIT", 10.0, "CREDIT", "r", fixedDate));
            assertEquals(2, set.size());
        }
    }

    // =====================================================================
    // Spy-based interaction tests
    // =====================================================================
    @Nested
    @DisplayName("Spy / interaction verification")
    class SpyTests {

        @Test
        void eachSetter_isInvokedExactlyOnce() {
            spyTransaction.setTransactionId(1);
            spyTransaction.setAccountNumber(2L);
            spyTransaction.setTransactionType("DEPOSIT");
            spyTransaction.setAmount(3.0);
            spyTransaction.setEntryType("CREDIT");
            spyTransaction.setTransactionReference("ref");
            spyTransaction.setTransactionDate(fixedDate);

            verify(spyTransaction, times(1)).setTransactionId(1);
            verify(spyTransaction, times(1)).setAccountNumber(2L);
            verify(spyTransaction, times(1)).setTransactionType("DEPOSIT");
            verify(spyTransaction, times(1)).setAmount(3.0);
            verify(spyTransaction, times(1)).setEntryType("CREDIT");
            verify(spyTransaction, times(1)).setTransactionReference("ref");
            verify(spyTransaction, times(1)).setTransactionDate(fixedDate);
            verifyNoMoreInteractions(spyTransaction);
        }

        @Test
        void settersInvokedInOrder_areRecordedInOrder() {
            spyTransaction.setAccountNumber(10L);
            spyTransaction.setAmount(20.0);
            spyTransaction.setEntryType("DEBIT");

            InOrder inOrder = inOrder(spyTransaction);
            inOrder.verify(spyTransaction).setAccountNumber(10L);
            inOrder.verify(spyTransaction).setAmount(20.0);
            inOrder.verify(spyTransaction).setEntryType("DEBIT");
        }

        @Test
        void unusedSetters_areNeverInvoked() {
            spyTransaction.setAmount(5.0);
            verify(spyTransaction, never()).setAccountNumber(anyLong());
            verify(spyTransaction, never()).setTransactionType(anyString());
            verify(spyTransaction, never()).setTransactionDate(any());
        }

        @Test
        void toString_doesNotRouteThroughGetters() {
            spyTransaction.setAmount(5.0);
            clearInvocations(spyTransaction);
            spyTransaction.toString();
            verify(spyTransaction, never()).getAmount();
            verify(spyTransaction, never()).getAccountNumber();
        }

        @Test
        void stubbedGetter_overridesRealValue_onSpy() {
            spyTransaction.setAmount(5.0);
            doReturn(99.0).when(spyTransaction).getAmount();
            assertEquals(99.0, spyTransaction.getAmount());
        }

        @Test
        void stubbedSetter_canBeMadeToThrow_andStateStaysUnchanged() {
            doThrow(new IllegalStateException("locked")).when(spyTransaction).setAmount(anyDouble());
            assertThrows(IllegalStateException.class, () -> spyTransaction.setAmount(1.0));
            assertEquals(0.0, spyTransaction.getAmount());
        }
    }

    // =====================================================================
    // Realistic end-to-end scenarios for the model
    // =====================================================================
    @Nested
    @DisplayName("Realistic scenarios")
    class ScenarioTests {

        @ParameterizedTest(name = "{0} / {1} / {2}")
        @CsvSource({
                "DEPOSIT,    CREDIT, D",
                "WITHDRAWAL, DEBIT,  W",
                "TRANSFER,   DEBIT,  TFR",
                "TRANSFER,   CREDIT, TFR"
        })
        void validCombinations_buildConsistentTransactions(String type, String entry, String prefix) {
            Transaction t = new Transaction(1001L, type, 100.0, entry, reference(prefix), fixedDate);
            assertAll(
                    () -> assertEquals(type, t.getTransactionType()),
                    () -> assertEquals(entry, t.getEntryType()),
                    () -> assertTrue(referencePattern.matcher(t.getTransactionReference()).matches()),
                    () -> assertTrue(t.getTransactionReference().contains("-" + prefix + "-"))
            );
        }

        @ParameterizedTest(name = "{0} | {1} | {2} | {3}")
        @MethodSource("tests.TransactionTest#fullArgumentSets")
        void constructor_roundTripsDiverseArgumentSets(long acct, String type, double amt, String entry) {
            Transaction t = new Transaction(acct, type, amt, entry, reference("D"), fixedDate);
            assertAll(
                    () -> assertEquals(acct, t.getAccountNumber()),
                    () -> assertEquals(type, t.getTransactionType()),
                    () -> assertEquals(amt, t.getAmount()),
                    () -> assertEquals(entry, t.getEntryType())
            );
        }

        @Test
        void setterBasedConstruction_matchesConstructorBasedConstruction() {
            String ref = reference("D");
            Transaction viaCtor = new Transaction(5L, "DEPOSIT", 9.0, "CREDIT", ref, fixedDate);

            Transaction viaSetters = new Transaction();
            viaSetters.setAccountNumber(5L);
            viaSetters.setTransactionType("DEPOSIT");
            viaSetters.setAmount(9.0);
            viaSetters.setEntryType("CREDIT");
            viaSetters.setTransactionReference(ref);
            viaSetters.setTransactionDate(fixedDate);

            assertEquals(viaCtor.toString(), viaSetters.toString());
        }

        @Test
        void dbAssignedId_canBeSetAfterConstruction() {
            Transaction t = fullTransaction();
            assertEquals(0, t.getTransactionId());
            t.setTransactionId(321);
            assertEquals(321, t.getTransactionId());
        }

        @Test
        void collectionOfTransactions_canBeStreamedAndSummed() {
            java.util.List<Transaction> list = java.util.List.of(
                    new Transaction(1L, "DEPOSIT", 100.0, "CREDIT", reference("D"), fixedDate),
                    new Transaction(1L, "WITHDRAWAL", 40.0, "DEBIT", reference("W"), fixedDate),
                    new Transaction(1L, "TRANSFER", 10.0, "DEBIT", reference("TFR"), fixedDate));

            double net = list.stream()
                    .mapToDouble(t -> "CREDIT".equals(t.getEntryType()) ? t.getAmount() : -t.getAmount())
                    .sum();
            long debits = list.stream().filter(t -> "DEBIT".equals(t.getEntryType())).count();

            assertAll(
                    () -> assertEquals(50.0, net, 1e-9),
                    () -> assertEquals(2, debits)
            );
        }
    }

    static Stream<org.junit.jupiter.params.provider.Arguments> fullArgumentSets() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of(1L, "DEPOSIT", 0.01, "CREDIT"),
                org.junit.jupiter.params.provider.Arguments.of(Long.MAX_VALUE, "WITHDRAWAL", Double.MAX_VALUE, "DEBIT"),
                org.junit.jupiter.params.provider.Arguments.of(0L, "TRANSFER", 0.0, "DEBIT"),
                org.junit.jupiter.params.provider.Arguments.of(-1L, null, -5.0, null),
                org.junit.jupiter.params.provider.Arguments.of(Long.MIN_VALUE, "", Double.NaN, ""),
                org.junit.jupiter.params.provider.Arguments.of(42L, "UNKNOWN", Double.POSITIVE_INFINITY, "UNKNOWN")
        );
    }
}