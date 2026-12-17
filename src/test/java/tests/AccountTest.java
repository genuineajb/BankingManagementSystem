package tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDate;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.banking.model.Account;
import com.banking.model.CurrentAccount;
import com.banking.model.SavingsAccount;

/**
 * Unit tests for Account, plus the polymorphic behaviour it gets from SavingsAccount and CurrentAccount
 * (canWithdraw/canTransfer are template methods that call the overridable getMinimumBalance() and
 * calculateTransferFee()).
 *
 * Account has no collaborators, so Mockito is used where it adds real value:
 *  - a partial mock (@Mock with CALLS_REAL_METHODS) proves canWithdraw/canTransfer delegate to the
 *    overridable hooks, and
 *  - @Mock LocalDate + @InjectMocks Account proves a collaborator is injected into creationDate.
 *    Mocking LocalDate (a final JDK class) needs Mockito 5's default inline mock maker.
 *
 * Several tests deliberately document current behaviour for unusual inputs (negative amounts, NaN,
 * infinity). Account performs no validation of its own; BankingOperations/InputUtility do that.
 *
 * Requires: junit-jupiter (incl. params), mockito-core 5.x, mockito-junit-jupiter, Java 11+.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Account")
class AccountTest {

    private static LocalDate fixedDate;

    private Account account;

    @BeforeAll
    static void initFixtures() {
        fixedDate = LocalDate.of(2024, 1, 15);
    }

    @AfterAll
    static void releaseFixtures() {
        fixedDate = null;
    }

    @BeforeEach
    void setUp() {
        account = new Account(1, 1234567890L, "Savings");
    }

    @AfterEach
    void tearDown() {
        account = null;
    }

    // =====================================================================
    // Constructors
    // =====================================================================

    @Nested
    @DisplayName("constructors")
    class Constructors {

        @Test
        @DisplayName("no-arg constructor leaves every field at its default")
        void noArg_leavesDefaults() {
            Account blank = new Account();

            assertEquals(0, blank.getCustomerId());
            assertEquals(0L, blank.getAccountNumber());
            assertEquals(0.0, blank.getBalance());
            assertNull(blank.getAccountType());
            assertNull(blank.getCreationDate());
        }

        @ParameterizedTest(name = "customer {0}, account {1}, type ''{2}''")
        @CsvSource({
                "1, 1234567890, Savings",
                "0, 0, Current",
                "-1, -1, ''",
                "2147483647, 9223372036854775807, Savings",
                "-2147483648, -9223372036854775808, Current",
                "5, 42, checking"
        })
        @DisplayName("three-arg constructor stores its arguments, opens at zero balance, and sets no date")
        void threeArg_storesArgumentsWithZeroBalance(int customerId, long accNum, String type) {
            Account created = new Account(customerId, accNum, type);

            assertEquals(customerId, created.getCustomerId());
            assertEquals(accNum, created.getAccountNumber());
            assertEquals(type, created.getAccountType());
            assertEquals(0.0, created.getBalance());
            assertNull(created.getCreationDate(), "the database, not the constructor, supplies the date");
        }

        @ParameterizedTest(name = "type = {0}")
        @NullSource
        @DisplayName("three-arg constructor accepts a null type without throwing")
        void threeArg_nullType_isAccepted(String type) {
            Account created = assertDoesNotThrow(() -> new Account(1, 1L, type));

            assertNull(created.getAccountType());
        }
    }

    // =====================================================================
    // Getters and setters
    // =====================================================================

    @Nested
    @DisplayName("getters and setters")
    class Accessors {

        @ParameterizedTest(name = "customerId {0}")
        @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 1, 42, Integer.MAX_VALUE})
        void customerId_roundTrips(int value) {
            account.setCustomerId(value);

            assertEquals(value, account.getCustomerId());
        }

        @ParameterizedTest(name = "accountNumber {0}")
        @ValueSource(longs = {Long.MIN_VALUE, -1L, 0L, 1L, 1_000_000_000L, 9_999_999_999L, Long.MAX_VALUE})
        void accountNumber_roundTrips(long value) {
            account.setAccountNumber(value);

            assertEquals(value, account.getAccountNumber());
        }

        @ParameterizedTest(name = "balance {0}")
        @ValueSource(doubles = {0.0, -0.0, 0.01, 99.99, 100.0, 12345.67, -100.5, 1e9,
                Double.MAX_VALUE, Double.MIN_VALUE, Double.NaN,
                Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY})
        @DisplayName("balance round-trips every double, including unusual values (setter does not validate)")
        void balance_roundTrips(double value) {
            account.setBalance(value);

            assertEquals(value, account.getBalance());
        }

        @ParameterizedTest(name = "type ''{0}''")
        @NullAndEmptySource
        @ValueSource(strings = {"Savings", "Current", "savings", "CURRENT", "  ", "Checking", "Sävings 💰",
                "a very long account type string that is well beyond the VARCHAR(20) column in the schema"})
        @DisplayName("accountType round-trips any string, including null (setter does not validate)")
        void accountType_roundTrips(String value) {
            account.setAccountType(value);

            assertEquals(value, account.getAccountType());
        }

        @ParameterizedTest(name = "date {0}")
        @ValueSource(strings = {"2024-01-15", "1970-01-01", "2024-02-29", "9999-12-31", "0000-01-01"})
        void creationDate_roundTrips(String isoDate) {
            LocalDate date = LocalDate.parse(isoDate);

            account.setCreationDate(date);

            assertEquals(date, account.getCreationDate());
        }

        @Test
        @DisplayName("creationDate can be cleared back to null")
        void creationDate_canBeReset() {
            account.setCreationDate(fixedDate);
            account.setCreationDate(null);

            assertNull(account.getCreationDate());
        }

        @Test
        @DisplayName("setting one field leaves every other field untouched")
        void setters_areIndependent() {
            account.setBalance(250.0);
            account.setCreationDate(fixedDate);

            account.setCustomerId(9);
            account.setAccountNumber(777L);
            account.setAccountType("Current");

            assertEquals(250.0, account.getBalance());
            assertEquals(fixedDate, account.getCreationDate());
            assertEquals(9, account.getCustomerId());
            assertEquals(777L, account.getAccountNumber());
            assertEquals("Current", account.getAccountType());
        }
    }

    // =====================================================================
    // Base business rules (minimum balance 0, no transfer fee)
    // =====================================================================

    @Nested
    @DisplayName("base rules: minimum balance, withdrawal and transfer checks")
    class BaseRules {

        @ParameterizedTest(name = "balance {0}")
        @ValueSource(doubles = {-500.0, 0.0, 100.0, 1_000_000.0})
        @DisplayName("minimum balance is always 0, whatever the balance")
        void getMinimumBalance_isZero(double balance) {
            account.setBalance(balance);

            assertEquals(0.0, account.getMinimumBalance());
        }

        @ParameterizedTest(name = "fee on {0}")
        @ValueSource(doubles = {-1000.0, -0.01, 0.0, 0.01, 199.99, 200.0, 1_000_000.0, Double.MAX_VALUE,
                Double.NaN, Double.POSITIVE_INFINITY})
        @DisplayName("base transfer fee is always 0")
        void calculateTransferFee_isZero(double amount) {
            assertEquals(0.0, account.calculateTransferFee(amount));
        }

        @ParameterizedTest(name = "balance {0}, withdraw {1} -> {2}")
        @CsvSource({
                "100, 50, true",
                "100, 100, true",
                "100, 100.01, false",
                "100, 0, true",
                "0, 0, true",
                "0, 0.01, false",
                "-1, 0, false",
                "-50, 10, false",
                "1000000000.99, 1000000000.99, true",
                "1.7976931348623157E308, 1.7976931348623157E308, true",
                // Account does not validate amounts: a negative withdrawal is treated as a credit
                "50, -10, true",
                // Floating-point limitation of double: 0.1 + 0.2 != 0.3
                "0.3, 0.30000000000000004, false",
                // Unusual doubles
                "100, NaN, false",
                "100, Infinity, false",
                "100, -Infinity, true",
                "NaN, 10, false",
                "Infinity, 1000000, true",
                "Infinity, Infinity, false"
        })
        @DisplayName("canWithdraw is true only when balance - amount stays at or above the minimum")
        void canWithdraw_comparesAgainstMinimum(double balance, double amount, boolean expected) {
            account.setBalance(balance);

            assertEquals(expected, account.canWithdraw(amount));
        }

        @ParameterizedTest(name = "balance {0}, transfer {1} -> {2}")
        @CsvSource({
                "100, 50, true",
                "100, 100, true",
                "100, 100.01, false",
                "0, 0, true",
                "0, 0.01, false",
                "-1, 0, false",
                "100, NaN, false",
                "NaN, 10, false"
        })
        @DisplayName("canTransfer matches canWithdraw when there is no fee")
        void canTransfer_withoutFee_matchesCanWithdraw(double balance, double amount, boolean expected) {
            account.setBalance(balance);

            assertEquals(expected, account.canTransfer(amount));
            assertEquals(account.canWithdraw(amount), account.canTransfer(amount));
        }

        @Test
        @DisplayName("rule checks are read-only: they never change the balance")
        void ruleChecks_doNotMutateBalance() {
            account.setBalance(75.5);

            account.canWithdraw(10);
            account.canTransfer(10);
            account.calculateTransferFee(10);
            account.getMinimumBalance();

            assertEquals(75.5, account.getBalance());
        }
    }

    // =====================================================================
    // toString
    // =====================================================================

    @Nested
    @DisplayName("toString")
    class ToStringTests {

        @Test
        @DisplayName("prints every field in the documented format")
        void toString_fullAccount() {
            account.setBalance(50.5);
            account.setCreationDate(fixedDate);

            assertEquals("Account 1234567890: [customerId=1, balance=50.5, account type=Savings, "
                    + "account created on: 2024-01-15]", account.toString());
        }

        @Test
        @DisplayName("null type and date print as 'null' instead of throwing")
        void toString_nullFields() {
            Account blank = new Account();

            assertEquals("Account 0: [customerId=0, balance=0.0, account type=null, "
                    + "account created on: null]", blank.toString());
        }

        @ParameterizedTest(name = "balance {0}")
        @ValueSource(doubles = {0.0, -25.75, 1e9, Double.NaN})
        void toString_containsBalance(double balance) {
            account.setBalance(balance);

            assertTrue(account.toString().contains("balance=" + balance));
        }
    }

    // =====================================================================
    // Mockito: partial mock proves the template-method design
    // =====================================================================

    @Nested
    @DisplayName("Mockito: canWithdraw/canTransfer delegate to the overridable hooks")
    class TemplateMethodDelegation {

        @Mock(answer = Answers.CALLS_REAL_METHODS)
        private Account partialAccount;

        @ParameterizedTest(name = "minimum {0}, balance {1}, withdraw {2} -> {3}")
        @CsvSource({
                "100, 150, 50, true",
                "100, 150, 50.01, false",
                "-20, 0, 20, true",
                "-20, 0, 20.01, false",
                "0, 10, 10, true"
        })
        void canWithdraw_usesGetMinimumBalance(double minimum, double balance, double amount, boolean expected) {
            doReturn(minimum).when(partialAccount).getMinimumBalance();
            partialAccount.setBalance(balance);

            assertEquals(expected, partialAccount.canWithdraw(amount));
            verify(partialAccount, atLeastOnce()).getMinimumBalance();
        }

        @ParameterizedTest(name = "fee {0}, balance {1}, transfer {2} -> {3}")
        @CsvSource({
                "5, 105, 100, true",
                "5, 104.99, 100, false",
                "0, 100, 100, true",
                "0.01, 100, 100, false"
        })
        void canTransfer_subtractsFeeFromBalance(double fee, double balance, double amount, boolean expected) {
            doReturn(fee).when(partialAccount).calculateTransferFee(amount);
            doReturn(0.0).when(partialAccount).getMinimumBalance();
            partialAccount.setBalance(balance);

            assertEquals(expected, partialAccount.canTransfer(amount));
            verify(partialAccount).calculateTransferFee(amount);
        }

        @Test
        @DisplayName("canWithdraw does not charge the transfer fee")
        void canWithdraw_ignoresTransferFee() {
            doReturn(50.0).when(partialAccount).calculateTransferFee(anyDouble());
            doReturn(0.0).when(partialAccount).getMinimumBalance();
            partialAccount.setBalance(100.0);

            assertTrue(partialAccount.canWithdraw(100.0));
            verify(partialAccount, never()).calculateTransferFee(anyDouble());
        }
    }

    // =====================================================================
    // Mockito: @InjectMocks wires a mocked collaborator into the Account
    // =====================================================================

    @Nested
    @DisplayName("Mockito: injected collaborator")
    class InjectedCollaborator {

        @Mock
        private LocalDate mockedDate;

        @InjectMocks
        private Account injectedAccount = new Account();

        @Test
        @DisplayName("the mocked LocalDate is injected into creationDate")
        void mockedDate_isInjected() {
            assertSame(mockedDate, injectedAccount.getCreationDate());
        }

        @Test
        @DisplayName("toString prints whatever the injected date prints")
        void toString_usesInjectedDate() {
            when(mockedDate.toString()).thenReturn("2030-12-31");

            assertTrue(injectedAccount.toString().contains("account created on: 2030-12-31"));
        }

        @Test
        @DisplayName("injection does not disturb the other fields")
        void injection_leavesOtherFieldsAtDefaults() {
            assertEquals(0, injectedAccount.getCustomerId());
            assertEquals(0L, injectedAccount.getAccountNumber());
            assertEquals(0.0, injectedAccount.getBalance());
            assertNull(injectedAccount.getAccountType());
        }
    }

    // =====================================================================
    // Subclasses: the behaviour Account is designed to support
    // =====================================================================

    @Nested
    @DisplayName("SavingsAccount (via an Account reference)")
    class SavingsBehaviour {

        @Test
        void noArgConstructor_setsType() {
            assertEquals("Savings", new SavingsAccount().getAccountType());
        }

        @Test
        @DisplayName("three-arg constructor keeps whatever type string it is given")
        void threeArgConstructor_doesNotForceType() {
            Account mislabelled = new SavingsAccount(1, 5L, "Current");

            assertEquals("Current", mislabelled.getAccountType());
            assertEquals(100.0, mislabelled.getMinimumBalance(), "the rules follow the class, not the label");
            assertEquals(0.0, mislabelled.getBalance());
        }

        @ParameterizedTest(name = "any balance {0}")
        @ValueSource(doubles = {-10.0, 0.0, 99.99, 100.0, 5000.0})
        void minimumBalance_isAlwaysOneHundred(double balance) {
            Account savings = new SavingsAccount(1, 5L, "Savings");
            savings.setBalance(balance);

            assertEquals(100.0, savings.getMinimumBalance());
        }

        @ParameterizedTest(name = "balance {0}, withdraw {1} -> {2}")
        @CsvSource({
                "150, 50, true",
                "500, 400, true",
                "150, 50.01, false",
                "500, 400.01, false",
                "100, 0, true",
                "100, 0.01, false",
                "99.99, 0, false",
                "50, 10, false",
                "0, 1, false",
                "0, 0, false"
        })
        @DisplayName("withdrawals may never leave a savings balance below $100")
        void canWithdraw_enforcesHundredDollarMinimum(double balance, double amount, boolean expected) {
            Account savings = new SavingsAccount(1, 5L, "Savings");
            savings.setBalance(balance);

            assertEquals(expected, savings.canWithdraw(amount));
        }

        @ParameterizedTest(name = "balance {0}, transfer {1} -> {2}")
        @CsvSource({
                "300, 200, true",
                "1000, 900, true",
                "300, 200.01, false",
                "100, 0.01, false",
                "100, 0, true",
                "99.99, 0, false"
        })
        @DisplayName("transfers also may not leave a savings balance below $100")
        void canTransfer_enforcesHundredDollarMinimum(double balance, double amount, boolean expected) {
            Account savings = new SavingsAccount(1, 5L, "Savings");
            savings.setBalance(balance);

            assertEquals(expected, savings.canTransfer(amount));
        }

        @ParameterizedTest(name = "fee on {0}")
        @ValueSource(doubles = {0.0, 199.99, 200.0, 500.0, 1_000_000.0})
        void transferFee_isZero(double amount) {
            assertEquals(0.0, new SavingsAccount().calculateTransferFee(amount));
        }
    }

    @Nested
    @DisplayName("CurrentAccount (via an Account reference)")
    class CurrentBehaviour {

        @Test
        void noArgConstructor_setsType() {
            assertEquals("Current", new CurrentAccount().getAccountType());
        }

        @Test
        void minimumBalance_isZero() {
            assertEquals(0.0, new CurrentAccount(1, 5L, "Current").getMinimumBalance());
        }

        @ParameterizedTest(name = "fee on {0} = {1}")
        @CsvSource({
                "0, 0.0",
                "199.99, 0.0",
                "-500, 0.0",
                "200, 4.0",
                "250, 5.0",
                "333.33, 6.67",
                "1000, 20.0",
                "1000000, 20000.0",
                // HALF_EVEN rounding on exact ties: ...005 rounds to the even cent
                "200.25, 4.0",
                "200.75, 4.02",
                "200.5, 4.01"
        })
        @DisplayName("2% fee applies from $200 upward, rounded to cents with HALF_EVEN")
        void calculateTransferFee_twoPercentFromThreshold(double amount, double expectedFee) {
            assertEquals(expectedFee, new CurrentAccount().calculateTransferFee(amount), 0.00001);
        }

        @ParameterizedTest(name = "fee on {0}")
        @ValueSource(doubles = {Double.NaN, Double.POSITIVE_INFINITY})
        @DisplayName("fee calculation rejects NaN and +Infinity with NumberFormatException")
        void calculateTransferFee_nonFiniteAmount_throws(double amount) {
            assertThrows(NumberFormatException.class, () -> new CurrentAccount().calculateTransferFee(amount));
        }

        @Test
        @DisplayName("-Infinity is below the threshold, so it is charged nothing")
        void calculateTransferFee_negativeInfinity_isZero() {
            assertEquals(0.0, new CurrentAccount().calculateTransferFee(Double.NEGATIVE_INFINITY));
        }

        @ParameterizedTest(name = "balance {0}, withdraw {1} -> {2}")
        @CsvSource({
                "100, 100, true",
                "200, 200, true",
                "100, 100.01, false",
                "0, 1, false",
                "0, 0, true"
        })
        @DisplayName("withdrawals need only a sufficient balance; the transfer fee never applies")
        void canWithdraw_noMinimumAndNoFee(double balance, double amount, boolean expected) {
            Account current = new CurrentAccount(1, 5L, "Current");
            current.setBalance(balance);

            assertEquals(expected, current.canWithdraw(amount));
        }

        @ParameterizedTest(name = "balance {0}, transfer {1} -> {2}")
        @CsvSource({
                "1000, 150, true",
                "200, 199.99, true",
                "204, 200, true",
                "203.99, 200, false",
                "1000, 980, true",
                "1000, 1000, false",
                "100, 100, true",
                "100, 100.01, false",
                "0, 1, false"
        })
        @DisplayName("transfers must cover the amount plus the fee")
        void canTransfer_includesFee(double balance, double amount, boolean expected) {
            Account current = new CurrentAccount(1, 5L, "Current");
            current.setBalance(balance);

            assertEquals(expected, current.canTransfer(amount));
        }
    }
}