package tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mockito.stubbing.OngoingStubbing;

import com.banking.database.DBConnection;
import com.banking.exception.DuplicateEmailException;
import com.banking.exception.InsufficientBalanceException;
import com.banking.exception.InvalidAccountException;
import com.banking.exception.InvalidAmountException;
import com.banking.exception.SameAccountInTransferException;
import com.banking.operations.BankingOperations;
import com.banking.utility.AccountNumberGenerator;
import com.banking.utility.InputUtility;

/**
 * Unit tests for BankingOperations (JUnit 5 + Mockito only).
 *
 * How the isolation works:
 *  - BankingOperations calls "new DBConnection()" in every method, so DBConnection construction is
 *    intercepted with MockedConstruction and always hands back a mocked JDBC Connection.
 *  - InputUtility and AccountNumberGenerator are static, so they are replaced with MockedStatic.
 *  - Each SQL statement gets its own mocked PreparedStatement so tests can verify exactly what was
 *    written, and whether commit/rollback happened.
 *
 * Tests tagged "known-defect" describe behaviour the spec requires but the current
 * BankingOperations code does not yet provide. They are expected to FAIL until the code is fixed.
 * Run without them using:  mvn test -DexcludedGroups=known-defect
 *
 * Requires: mockito-core 5.x (inline mock maker is the default, needed for mockStatic and
 * mockConstruction), mockito-junit-jupiter, junit-jupiter (incl. params), Java 11+.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT) // shared default stubs in setUp are not used by every test
@DisplayName("BankingOperations")
class BankingOperationsTest {

    private static final long ACC_A = 1_111_111_111L;
    private static final long ACC_B = 2_222_222_222L;
    private static final long GENERATED_ACC = 1_234_567_890L;

    private static PrintStream originalOut;

    // ---------- JDBC mocks (one PreparedStatement per SQL statement) ----------
    @Mock private Connection conn;
    @Mock private PreparedStatement customerSelectPs;
    @Mock private PreparedStatement customerInsertPs;
    @Mock private PreparedStatement accountSelectPs;
    @Mock private PreparedStatement accountInsertPs;
    @Mock private PreparedStatement updatePs;
    @Mock private PreparedStatement txnInsertPs;
    @Mock private PreparedStatement historyPs;

    @Mock private ResultSet customerRs;
    @Mock private ResultSet customerKeysRs;
    @Mock private ResultSet accountRs;
    @Mock private ResultSet txnKeysRs;
    @Mock private ResultSet historyRs;

    @InjectMocks private BankingOperations bankingOperations;

    private MockedStatic<InputUtility> input;
    private MockedStatic<AccountNumberGenerator> accNumGen;
    private MockedConstruction<DBConnection> dbConstruction;

    private ByteArrayOutputStream outContent;
    private SQLException connectionFailure;

    // =====================================================================
    // Lifecycle
    // =====================================================================

    @BeforeAll
    static void saveStdout() {
        originalOut = System.out;
    }

    @AfterAll
    static void restoreStdout() {
        System.setOut(originalOut);
    }

    @BeforeEach
    void setUp() throws Exception {
        outContent = new ByteArrayOutputStream();
        System.setOut(new PrintStream(outContent, true));
        connectionFailure = null;

        input = mockStatic(InputUtility.class);
        accNumGen = mockStatic(AccountNumberGenerator.class);
        dbConstruction = mockConstruction(DBConnection.class, (mock, context) -> {
            if (connectionFailure != null) {
                when(mock.getConnection()).thenThrow(connectionFailure);
            } else {
                when(mock.getConnection()).thenReturn(conn);
            }
        });

        // default console input
        input.when(() -> InputUtility.readName(anyString())).thenReturn("Alice Smith");
        input.when(() -> InputUtility.readEmail(anyString())).thenReturn("alice@example.com");
        input.when(() -> InputUtility.readPhoneNumber(anyString())).thenReturn("5551234567");
        input.when(() -> InputUtility.readInt(anyString())).thenReturn(1);
        input.when(() -> InputUtility.readIntWithinRange(anyString(), anyInt(), anyInt())).thenReturn(1);
        input.when(() -> InputUtility.readLong(anyString())).thenReturn(ACC_A);
        input.when(() -> InputUtility.readPositiveAmount(anyString())).thenReturn(50.0);
        accNumGen.when(AccountNumberGenerator::generate).thenReturn(GENERATED_ACC);

        // route each SQL statement to its own mock
        when(conn.prepareStatement(contains("SELECT * FROM customers"))).thenReturn(customerSelectPs);
        when(conn.prepareStatement(contains("SELECT * FROM accounts"))).thenReturn(accountSelectPs);
        when(conn.prepareStatement(contains("UPDATE accounts"))).thenReturn(updatePs);
        when(conn.prepareStatement(contains("INSERT INTO accounts"))).thenReturn(accountInsertPs);
        when(conn.prepareStatement(contains("SELECT t.* FROM transactions"))).thenReturn(historyPs);
        when(conn.prepareStatement(contains("INSERT INTO transactions"), eq(Statement.RETURN_GENERATED_KEYS)))
                .thenReturn(txnInsertPs);
        when(conn.prepareStatement(contains("INSERT INTO customers"), eq(Statement.RETURN_GENERATED_KEYS)))
                .thenReturn(customerInsertPs);

        when(customerSelectPs.executeQuery()).thenReturn(customerRs);
        when(accountSelectPs.executeQuery()).thenReturn(accountRs);
        when(historyPs.executeQuery()).thenReturn(historyRs);

        when(updatePs.executeUpdate()).thenReturn(1);
        when(txnInsertPs.executeUpdate()).thenReturn(1);
        when(customerInsertPs.executeUpdate()).thenReturn(1);
        when(accountInsertPs.executeUpdate()).thenReturn(1);

        when(txnInsertPs.getGeneratedKeys()).thenReturn(txnKeysRs);
        when(txnKeysRs.next()).thenReturn(true);
        when(txnKeysRs.getInt(1)).thenReturn(99);
        when(customerInsertPs.getGeneratedKeys()).thenReturn(customerKeysRs);
        when(customerKeysRs.next()).thenReturn(true);
        when(customerKeysRs.getInt(1)).thenReturn(7);

        when(accountRs.getDate("created_date")).thenReturn(java.sql.Date.valueOf("2024-01-15"));
        when(historyRs.getTimestamp("transaction_date")).thenReturn(Timestamp.valueOf("2024-03-01 10:15:30"));
    }

    @AfterEach
    void tearDown() {
        dbConstruction.close();
        accNumGen.close();
        input.close();
        System.setOut(originalOut);
    }

    // =====================================================================
    // Cross-cutting behaviour, run against every menu operation
    // =====================================================================

    @FunctionalInterface
    interface Call {
        void run(BankingOperations ops) throws Exception;
    }

    enum Operation {
        CREATE_CUSTOMER(BankingOperations::createCustomer),
        CREATE_ACCOUNT(BankingOperations::createAccount),
        VIEW_CUSTOMER(BankingOperations::viewCustomerDetails),
        DEPOSIT(BankingOperations::depositMoney),
        WITHDRAW(BankingOperations::withdrawMoney),
        CHECK_BALANCE(BankingOperations::checkBalance),
        TRANSFER(BankingOperations::fundTransfer),
        HISTORY(BankingOperations::transactionHistory);

        private final Call call;

        Operation(Call call) {
            this.call = call;
        }

        void invoke(BankingOperations ops) throws Exception {
            call.run(ops);
        }
    }

    @ParameterizedTest(name = "{0}: console input failure propagates and no data is touched")
    @EnumSource(Operation.class)
    @DisplayName("Input failures propagate and never reach the database")
    void inputFailure_propagatesAndTouchesNoData(Operation op) {
        NoSuchElementException failure = new NoSuchElementException("input closed");
        input.when(() -> InputUtility.readName(anyString())).thenThrow(failure);
        input.when(() -> InputUtility.readEmail(anyString())).thenThrow(failure);
        input.when(() -> InputUtility.readPhoneNumber(anyString())).thenThrow(failure);
        input.when(() -> InputUtility.readInt(anyString())).thenThrow(failure);
        input.when(() -> InputUtility.readIntWithinRange(anyString(), anyInt(), anyInt())).thenThrow(failure);
        input.when(() -> InputUtility.readLong(anyString())).thenThrow(failure);
        input.when(() -> InputUtility.readPositiveAmount(anyString())).thenThrow(failure);

        NoSuchElementException thrown =
                assertThrows(NoSuchElementException.class, () -> op.invoke(bankingOperations));

        assertSame(failure, thrown);
        verifyNoInteractions(conn);
    }

    @ParameterizedTest(name = "{0}: unreachable database surfaces as SQLException")
    @EnumSource(Operation.class)
    @DisplayName("Database outages are reported, not swallowed")
    void databaseUnavailable_propagatesSqlException(Operation op) {
        connectionFailure = new SQLException("Connection refused");

        SQLException thrown = assertThrows(SQLException.class, () -> op.invoke(bankingOperations));

        assertSame(connectionFailure, thrown);
    }

    @ParameterizedTest(name = "{0}: unknown account number is rejected")
    @EnumSource(value = Operation.class, names = {"DEPOSIT", "WITHDRAW", "CHECK_BALANCE", "HISTORY"})
    @DisplayName("Operations on a non-existent account throw InvalidAccountException")
    void unknownAccount_throwsInvalidAccountException(Operation op) throws Exception {
        input.when(() -> InputUtility.readLong(anyString())).thenReturn(999L);
        when(accountRs.next()).thenReturn(false);

        InvalidAccountException ex =
                assertThrows(InvalidAccountException.class, () -> op.invoke(bankingOperations));

        assertNotNull(ex.getMessage());
        verify(accountSelectPs).setLong(1, 999L);
        verify(conn, never()).commit();
        verify(updatePs, never()).executeUpdate();
        verify(txnInsertPs, never()).executeUpdate();
    }

    // =====================================================================
    // createCustomer
    // =====================================================================

    @ParameterizedTest(name = "creates customer {0} <{1}>")
    @CsvSource({
            "Alice Smith, alice@example.com, 5551234567",
            "Bob O'Neil, bob.oneil@mail.org, 123456",
            "Zoë Müller, zoe@example.de, 004915112345678"
    })
    @DisplayName("createCustomer inserts the entered details and reports the generated id")
    void createCustomer_insertsEnteredDetails(String name, String email, String phone) throws Exception {
        input.when(() -> InputUtility.readName(anyString())).thenReturn(name);
        input.when(() -> InputUtility.readEmail(anyString())).thenReturn(email);
        input.when(() -> InputUtility.readPhoneNumber(anyString())).thenReturn(phone);

        bankingOperations.createCustomer();

        verify(customerInsertPs).setString(1, name);
        verify(customerInsertPs).setString(2, email);
        verify(customerInsertPs).setString(3, phone);
        verify(customerInsertPs).executeUpdate();
        assertTrue(output().contains("Customer 7 created."));
        input.verify(() -> InputUtility.readName(anyString()));
        input.verify(() -> InputUtility.readEmail(anyString()));
        input.verify(() -> InputUtility.readPhoneNumber(anyString()));
    }

    @Test
    @DisplayName("createCustomer: duplicate email becomes DuplicateEmailException")
    void createCustomer_duplicateEmail_throwsDuplicateEmailException() throws Exception {
        when(customerInsertPs.executeUpdate())
                .thenThrow(new SQLIntegrityConstraintViolationException("Duplicate entry for key 'email'"));

        DuplicateEmailException ex =
                assertThrows(DuplicateEmailException.class, () -> bankingOperations.createCustomer());

        assertNotNull(ex.getMessage());
        assertFalse(output().contains("created"));
    }

    @Test
    @DisplayName("createCustomer: other SQL errors are not mislabelled as duplicate emails")
    void createCustomer_otherSqlError_propagatesAsSqlException() throws Exception {
        when(customerInsertPs.executeUpdate()).thenThrow(new SQLException("Table 'customers' is full"));

        SQLException ex = assertThrows(SQLException.class, () -> bankingOperations.createCustomer());

        assertFalse(ex instanceof SQLIntegrityConstraintViolationException);
    }

    @ParameterizedTest(name = "insert affecting {0} rows is treated as a failure")
    @ValueSource(ints = {0, 2})
    @DisplayName("createCustomer: wrong row count throws SQLException")
    void createCustomer_wrongRowCount_throwsSqlException(int rows) throws Exception {
        when(customerInsertPs.executeUpdate()).thenReturn(rows);

        assertThrows(SQLException.class, () -> bankingOperations.createCustomer());

        assertFalse(output().contains("created"));
    }

    // =====================================================================
    // createAccount
    // =====================================================================

    @ParameterizedTest(name = "menu choice {0} creates a {1} account with zero balance")
    @CsvSource({"1, Savings", "2, Current"})
    @DisplayName("createAccount stores the chosen type, a generated number and a zero balance")
    void createAccount_storesChosenTypeWithZeroBalance(int choice, String expectedType) throws Exception {
        input.when(() -> InputUtility.readInt(anyString())).thenReturn(42);
        input.when(() -> InputUtility.readIntWithinRange(anyString(), anyInt(), anyInt())).thenReturn(choice);
        stubCustomerFound(42);

        bankingOperations.createAccount();

        verify(customerSelectPs).setInt(1, 42);
        verify(accountInsertPs).setLong(1, GENERATED_ACC);
        verify(accountInsertPs).setInt(2, 42);
        verify(accountInsertPs).setString(3, expectedType);
        verify(accountInsertPs).setDouble(4, 0.0);
        verify(accountInsertPs).setObject(eq(5), any(LocalDate.class));
        verify(accountInsertPs).executeUpdate();
        accNumGen.verify(AccountNumberGenerator::generate);
        input.verify(() -> InputUtility.readIntWithinRange(anyString(), eq(1), eq(2)));
        assertTrue(output().contains("Account " + GENERATED_ACC + " created."));
    }

    @Test
    @DisplayName("createAccount: account can only be created for an existing customer")
    void createAccount_customerMissing_throwsInvalidAccountException() throws Exception {
        input.when(() -> InputUtility.readInt(anyString())).thenReturn(404);
        when(customerRs.next()).thenReturn(false);

        assertThrows(InvalidAccountException.class, () -> bankingOperations.createAccount());

        verify(accountInsertPs, never()).executeUpdate();
        input.verify(() -> InputUtility.readIntWithinRange(anyString(), anyInt(), anyInt()), never());
        accNumGen.verify(AccountNumberGenerator::generate, never());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("createAccount: insert failure should propagate (currently swallowed and printed)")
    void createAccount_insertFailure_propagates() throws Exception {
        stubCustomerFound(1);
        when(accountInsertPs.executeUpdate()).thenThrow(new SQLException("FK violation"));

        assertThrows(SQLException.class, () -> bankingOperations.createAccount());
    }

    @Test
    @Tag("known-defect")
    @DisplayName("createAccount: wrong row count should propagate (currently swallowed and printed)")
    void createAccount_wrongRowCount_propagates() throws Exception {
        stubCustomerFound(1);
        when(accountInsertPs.executeUpdate()).thenReturn(0);

        assertThrows(SQLException.class, () -> bankingOperations.createAccount());
        assertFalse(output().contains("created."));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("createAccount: account numbers must be unique, so a collision retries with a new number")
    void createAccount_numberCollision_retriesWithNewNumber() throws Exception {
        stubCustomerFound(1);
        accNumGen.when(AccountNumberGenerator::generate).thenReturn(111L, 222L);
        when(accountInsertPs.executeUpdate())
                .thenThrow(new SQLIntegrityConstraintViolationException("Duplicate entry"))
                .thenReturn(1);

        bankingOperations.createAccount();

        verify(accountInsertPs).setLong(1, 222L);
        assertTrue(output().contains("Account 222 created."));
    }

    // =====================================================================
    // viewCustomerDetails
    // =====================================================================

    @ParameterizedTest(name = "customer id {0}")
    @ValueSource(ints = {1, 42, Integer.MAX_VALUE})
    @DisplayName("viewCustomerDetails prints the customer that was looked up")
    void viewCustomerDetails_existingCustomer_printsDetails(int id) throws Exception {
        input.when(() -> InputUtility.readInt(anyString())).thenReturn(id);
        stubCustomerFound(id);

        bankingOperations.viewCustomerDetails();

        verify(customerSelectPs).setInt(1, id);
        String printed = output();
        assertTrue(printed.contains("Alice Smith"));
        assertTrue(printed.contains("alice@example.com"));
        assertTrue(printed.contains("5551234567"));
    }

    @Test
    @DisplayName("viewCustomerDetails: unknown customer throws InvalidAccountException")
    void viewCustomerDetails_unknownCustomer_throwsInvalidAccountException() throws Exception {
        when(customerRs.next()).thenReturn(false);

        assertThrows(InvalidAccountException.class, () -> bankingOperations.viewCustomerDetails());
    }

    @Test
    @DisplayName("viewCustomerDetails: query failure propagates")
    void viewCustomerDetails_queryFailure_propagates() throws Exception {
        when(customerSelectPs.executeQuery()).thenThrow(new SQLException("query failed"));

        assertThrows(SQLException.class, () -> bankingOperations.viewCustomerDetails());
    }

    // =====================================================================
    // depositMoney
    // =====================================================================

    @ParameterizedTest(name = "deposit of {0}")
    @ValueSource(doubles = {0.01, 1.0, 99.99, 1_000.5, 1_000_000.0})
    @DisplayName("depositMoney credits the account and records a DEPOSIT row atomically")
    void depositMoney_validAmount_updatesBalanceAndRecordsTransaction(double amount) throws Exception {
        stubAccountLookups(current(ACC_A, 100.0));
        stubAmount(amount);

        bankingOperations.depositMoney();

        InOrder order = inOrder(conn, updatePs, txnInsertPs);
        order.verify(conn).setAutoCommit(false);
        order.verify(updatePs).executeUpdate();
        order.verify(txnInsertPs).executeUpdate();
        order.verify(conn).commit();
        verify(conn, never()).rollback();

        assertEquals(List.of(amount), doubles(updatePs, 1));
        assertEquals(List.of(ACC_A), longs(updatePs, 2));
        assertEquals(List.of(ACC_A), longs(txnInsertPs, 1));
        assertEquals(List.of("DEPOSIT"), strings(txnInsertPs, 2));
        assertEquals(List.of(amount), doubles(txnInsertPs, 3));
        assertEquals(List.of("CREDIT"), strings(txnInsertPs, 4));
        assertTrue(strings(txnInsertPs, 5).get(0).startsWith("TXN-D-"));
        assertTrue(output().contains("successful"));
    }

    @ParameterizedTest(name = "balance update touching {0} rows rolls everything back")
    @ValueSource(ints = {0, 2})
    @DisplayName("depositMoney: unexpected update row count rolls back and writes no history")
    void depositMoney_unexpectedUpdateCount_rollsBack(int rows) throws Exception {
        stubAccountLookups(current(ACC_A, 100.0));
        when(updatePs.executeUpdate()).thenReturn(rows);

        assertThrows(SQLException.class, () -> bankingOperations.depositMoney());

        verify(conn).rollback();
        verify(conn, never()).commit();
        verify(txnInsertPs, never()).executeUpdate();
        assertFalse(output().contains("successful"));
    }

    @Test
    @DisplayName("depositMoney: history insert failure rolls back the balance change")
    void depositMoney_historyInsertFails_rollsBack() throws Exception {
        stubAccountLookups(current(ACC_A, 100.0));
        when(txnInsertPs.executeUpdate()).thenThrow(new SQLException("disk full"));

        assertThrows(SQLException.class, () -> bankingOperations.depositMoney());

        verify(updatePs).executeUpdate();
        verify(conn).rollback();
        verify(conn, never()).commit();
        assertFalse(output().contains("successful"));
    }

    @ParameterizedTest(name = "history insert affecting {0} rows rolls back")
    @ValueSource(ints = {0, 2})
    @DisplayName("depositMoney: wrong history row count rolls back")
    void depositMoney_historyWrongRowCount_rollsBack(int rows) throws Exception {
        stubAccountLookups(current(ACC_A, 100.0));
        when(txnInsertPs.executeUpdate()).thenReturn(rows);

        assertThrows(SQLException.class, () -> bankingOperations.depositMoney());

        verify(conn).rollback();
        verify(conn, never()).commit();
    }

    // =====================================================================
    // withdrawMoney
    // =====================================================================

    @ParameterizedTest(name = "{0} account, balance {1}, withdraw {2} -> allowed={3}")
    @CsvSource({
            // Current accounts: any amount up to the full balance
            "Current, 100,    100,    true",
            "Current, 500,    500,    true",
            "Current, 100,    100.01, false",
            "Current, 0,      1,      false",
            // Savings accounts: the balance may never drop below 100
            "Savings, 150,    50,     true",
            "Savings, 500,    400,    true",
            "Savings, 150,    50.01,  false",
            "Savings, 500,    400.01, false",
            "Savings, 100,    0.01,   false",
            "Savings, 50,     10,     false",
            "Savings, 0,      1,      false"
    })
    @DisplayName("withdrawMoney enforces sufficient funds and the $100 savings minimum")
    void withdrawMoney_respectsBalanceRules(String type, double balance, double amount, boolean allowed)
            throws Exception {
        stubAccountLookups(row(type, ACC_A, balance));
        stubAmount(amount);

        if (allowed) {
            bankingOperations.withdrawMoney();

            InOrder order = inOrder(conn, updatePs, txnInsertPs);
            order.verify(conn).setAutoCommit(false);
            order.verify(updatePs).executeUpdate();
            order.verify(txnInsertPs).executeUpdate();
            order.verify(conn).commit();
            assertEquals(List.of("WITHDRAWAL"), strings(txnInsertPs, 2));
            assertEquals(List.of(amount), doubles(txnInsertPs, 3));
            assertEquals(List.of("DEBIT"), strings(txnInsertPs, 4));
            assertTrue(strings(txnInsertPs, 5).get(0).startsWith("TXN-W-"));
            assertTrue(output().contains("successful"));
        } else {
            assertThrows(InsufficientBalanceException.class, () -> bankingOperations.withdrawMoney());

            verify(conn, never()).commit();
            verify(updatePs, never()).executeUpdate();
            verify(txnInsertPs, never()).executeUpdate();
            assertFalse(output().contains("successful"));
        }
    }

    @Test
    @DisplayName("withdrawMoney: savings rejection message mentions the $100 minimum")
    void withdrawMoney_savingsBelowMinimum_messageMentionsMinimum() throws Exception {
        stubAccountLookups(savings(ACC_A, 150.0));
        stubAmount(60.0);

        InsufficientBalanceException ex =
                assertThrows(InsufficientBalanceException.class, () -> bankingOperations.withdrawMoney());

        assertTrue(ex.getMessage().contains("100"));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("withdrawMoney: balance must be DEDUCTED (currently the positive amount is passed to the UPDATE)")
    void withdrawMoney_deductsAmountFromBalance() throws Exception {
        stubAccountLookups(current(ACC_A, 500.0));
        stubAmount(120.0);

        bankingOperations.withdrawMoney();

        assertEquals(List.of(-120.0), doubles(updatePs, 1));
    }

    @ParameterizedTest(name = "balance update touching {0} rows rolls everything back")
    @ValueSource(ints = {0, 2})
    @DisplayName("withdrawMoney: unexpected update row count rolls back and writes no history")
    void withdrawMoney_unexpectedUpdateCount_rollsBack(int rows) throws Exception {
        stubAccountLookups(current(ACC_A, 500.0));
        when(updatePs.executeUpdate()).thenReturn(rows);

        assertThrows(SQLException.class, () -> bankingOperations.withdrawMoney());

        verify(conn).rollback();
        verify(conn, never()).commit();
        verify(txnInsertPs, never()).executeUpdate();
    }

    @Test
    @DisplayName("withdrawMoney: history insert failure rolls back the balance change")
    void withdrawMoney_historyInsertFails_rollsBack() throws Exception {
        stubAccountLookups(current(ACC_A, 500.0));
        when(txnInsertPs.executeUpdate()).thenThrow(new SQLException("disk full"));

        assertThrows(SQLException.class, () -> bankingOperations.withdrawMoney());

        verify(conn).rollback();
        verify(conn, never()).commit();
    }

    // =====================================================================
    // Defensive amount validation (spec: amounts must be greater than zero)
    // =====================================================================

    static Stream<Arguments> nonPositiveAmounts() {
        List<Arguments> args = new ArrayList<>();
        for (Operation op : new Operation[] {Operation.DEPOSIT, Operation.WITHDRAW, Operation.TRANSFER}) {
            for (double amount : new double[] {0.0, -0.01, -100.0}) {
                args.add(Arguments.of(op, amount));
            }
        }
        return args.stream();
    }

    @ParameterizedTest(name = "{0} with amount {1} is rejected")
    @MethodSource("nonPositiveAmounts")
    @Tag("known-defect")
    @DisplayName("Zero and negative amounts are rejected even if the input layer lets them through "
            + "(BankingOperations currently trusts InputUtility completely)")
    void nonPositiveAmount_isRejectedAndNothingIsWritten(Operation op, double amount) throws Exception {
        stubAccountLookups(current(ACC_A, 1_000.0), current(ACC_B, 1_000.0));
        stubAccountNumberInputs(ACC_A, ACC_B);
        stubAmount(amount);

        assertThrows(InvalidAmountException.class, () -> op.invoke(bankingOperations));

        verify(conn, never()).commit();
        verify(updatePs, never()).executeUpdate();
        verify(txnInsertPs, never()).executeUpdate();
    }

    // =====================================================================
    // checkBalance
    // =====================================================================

    @ParameterizedTest(name = "{0} account with balance {1}")
    @CsvSource({
            "Savings, 0.0",
            "Savings, 100.0",
            "Current, 250.75",
            "Current, 12345.67"
    })
    @DisplayName("checkBalance prints the stored balance and writes nothing")
    void checkBalance_printsBalance(String type, double balance) throws Exception {
        stubAccountLookups(row(type, ACC_A, balance));

        bankingOperations.checkBalance();

        assertTrue(output().contains("is: " + balance));
        verify(accountSelectPs).setLong(1, ACC_A);
        verify(updatePs, never()).executeUpdate();
        verify(txnInsertPs, never()).executeUpdate();
        verify(conn, never()).commit();
    }

    @Test
    @DisplayName("checkBalance: lookup failure propagates")
    void checkBalance_queryFailure_propagates() throws Exception {
        when(accountSelectPs.executeQuery()).thenThrow(new SQLException("query failed"));

        assertThrows(SQLException.class, () -> bankingOperations.checkBalance());
    }

    // =====================================================================
    // fundTransfer
    // =====================================================================

    @Test
    @DisplayName("fundTransfer: moves money, writes two rows with one shared reference, commits once")
    void fundTransfer_success_writesBothSidesAtomically() throws Exception {
        stubAccountLookups(current(ACC_A, 1_000.0), savings(ACC_B, 50.0));
        stubAccountNumberInputs(ACC_A, ACC_B);
        stubAmount(150.0); // at or under $200, so no fee

        bankingOperations.fundTransfer();

        Map<Long, Double> deltas = balanceDeltas(2);
        assertEquals(-150.0, deltas.get(ACC_A), 0.001);
        assertEquals(150.0, deltas.get(ACC_B), 0.001);

        assertEquals(List.of(ACC_A, ACC_B), longs(txnInsertPs, 1));
        assertEquals(List.of("TRANSFER", "TRANSFER"), strings(txnInsertPs, 2));
        assertEquals(List.of(150.0, 150.0), doubles(txnInsertPs, 3));
        assertEquals(List.of("DEBIT", "CREDIT"), strings(txnInsertPs, 4));

        List<String> references = strings(txnInsertPs, 5);
        assertEquals(references.get(0), references.get(1));
        assertTrue(references.get(0).startsWith("TXN-TFR-"));

        List<Timestamp> stamps = timestamps(txnInsertPs, 6);
        assertEquals(stamps.get(0), stamps.get(1));

        InOrder order = inOrder(conn);
        order.verify(conn).setAutoCommit(false);
        order.verify(conn).commit();
        verify(conn, never()).rollback();
        assertTrue(output().contains("successful"));
    }

    @Test
    @DisplayName("fundTransfer: Current sender pays a 2% fee above $200, receiver gets the full amount")
    void fundTransfer_currentSenderOver200_chargesFee() throws Exception {
        stubAccountLookups(current(ACC_A, 1_000.0), savings(ACC_B, 0.0));
        stubAccountNumberInputs(ACC_A, ACC_B);
        stubAmount(500.0);

        bankingOperations.fundTransfer();

        Map<Long, Double> deltas = balanceDeltas(2);
        assertEquals(-510.0, deltas.get(ACC_A), 0.001); // 500 + 2% fee
        assertEquals(500.0, deltas.get(ACC_B), 0.001);
        verify(conn).commit();
    }

    @Test
    @Tag("known-defect")
    @DisplayName("fundTransfer: a charged fee must also appear in the sender's history "
            + "(currently debited from the balance with no matching row)")
    void fundTransfer_fee_isRecordedInHistory() throws Exception {
        stubAccountLookups(current(ACC_A, 1_000.0), savings(ACC_B, 0.0));
        stubAccountNumberInputs(ACC_A, ACC_B);
        stubAmount(500.0);

        bankingOperations.fundTransfer();

        verify(txnInsertPs, times(3)).executeUpdate();
    }

    @Test
    @DisplayName("fundTransfer: sending to the same account is rejected")
    void fundTransfer_sameAccount_throwsSameAccountInTransferException() throws Exception {
        stubAccountLookups(current(ACC_A, 1_000.0), current(ACC_A, 1_000.0));
        stubAccountNumberInputs(ACC_A, ACC_A);

        assertThrows(SameAccountInTransferException.class, () -> bankingOperations.fundTransfer());

        verify(conn, never()).commit();
        verify(updatePs, never()).executeUpdate();
        verify(txnInsertPs, never()).executeUpdate();
    }

    @Test
    @DisplayName("fundTransfer: unknown sender is rejected")
    void fundTransfer_unknownSender_throwsInvalidAccountException() throws Exception {
        stubAccountLookups((AccountRow) null, current(ACC_B, 100.0));
        stubAccountNumberInputs(ACC_A, ACC_B);

        InvalidAccountException ex =
                assertThrows(InvalidAccountException.class, () -> bankingOperations.fundTransfer());

        assertTrue(ex.getMessage().toLowerCase().contains("sender"));
        verify(updatePs, never()).executeUpdate();
    }

    @Test
    @DisplayName("fundTransfer: unknown receiver is rejected")
    void fundTransfer_unknownReceiver_throwsInvalidAccountException() throws Exception {
        stubAccountLookups(current(ACC_A, 500.0), null);
        stubAccountNumberInputs(ACC_A, ACC_B);

        InvalidAccountException ex =
                assertThrows(InvalidAccountException.class, () -> bankingOperations.fundTransfer());

        assertTrue(ex.getMessage().toLowerCase().contains("receiver"));
        verify(updatePs, never()).executeUpdate();
    }

    @ParameterizedTest(name = "{0} sender, balance {1}, transfer {2} -> allowed={3}")
    @CsvSource({
            // Savings sender must keep at least 100
            "Savings, 300,  200,    true",
            "Savings, 1000, 900,    true",
            "Savings, 300,  200.01, false",
            "Savings, 100,  0.01,   false",
            "Savings, 50,   10,     false",
            // Current sender: plain balance check up to $200, fee counts toward the balance above that
            "Current, 100,  100,    true",
            "Current, 200,  200,    true",
            "Current, 1000, 980,    true",
            "Current, 100,  100.01, false",
            "Current, 1000, 1000,   false",
            "Current, 0,    1,      false"
    })
    @DisplayName("fundTransfer enforces sufficient funds, the savings minimum and the fee")
    void fundTransfer_respectsSenderBalanceRules(String type, double balance, double amount, boolean allowed)
            throws Exception {
        stubAccountLookups(row(type, ACC_A, balance), savings(ACC_B, 0.0));
        stubAccountNumberInputs(ACC_A, ACC_B);
        stubAmount(amount);

        if (allowed) {
            bankingOperations.fundTransfer();
            verify(conn).commit();
            verify(txnInsertPs, atLeast(2)).executeUpdate();
        } else {
            assertThrows(InsufficientBalanceException.class, () -> bankingOperations.fundTransfer());
            verify(conn, never()).commit();
            verify(updatePs, never()).executeUpdate();
            verify(txnInsertPs, never()).executeUpdate();
        }
    }

    @ParameterizedTest(name = "balance update #{0} fails")
    @ValueSource(ints = {0, 1})
    @DisplayName("fundTransfer is atomic: a failed balance update rolls back everything")
    void fundTransfer_balanceUpdateFails_rollsBackEverything(int failingUpdate) throws Exception {
        stubAccountLookups(current(ACC_A, 1_000.0), savings(ACC_B, 0.0));
        stubAccountNumberInputs(ACC_A, ACC_B);
        stubAmount(100.0);
        Integer[] results = {1, 1};
        results[failingUpdate] = 0;
        when(updatePs.executeUpdate()).thenReturn(results[0], results[1]);

        assertThrows(SQLException.class, () -> bankingOperations.fundTransfer());

        verify(conn).rollback();
        verify(conn, never()).commit();
        verify(txnInsertPs, never()).executeUpdate();
        assertFalse(output().contains("successful"));
    }

    @ParameterizedTest(name = "history insert #{0} fails")
    @ValueSource(ints = {0, 1})
    @DisplayName("fundTransfer is atomic: a failed history insert rolls back both balance updates")
    void fundTransfer_historyInsertFails_rollsBackEverything(int failingInsert) throws Exception {
        stubAccountLookups(current(ACC_A, 1_000.0), savings(ACC_B, 0.0));
        stubAccountNumberInputs(ACC_A, ACC_B);
        stubAmount(100.0);
        SQLException failure = new SQLException("insert failed");
        OngoingStubbing<Integer> stub = when(txnInsertPs.executeUpdate());
        if (failingInsert == 0) {
            stub.thenThrow(failure);
        } else {
            stub.thenReturn(1).thenThrow(failure);
        }

        SQLException thrown = assertThrows(SQLException.class, () -> bankingOperations.fundTransfer());

        assertSame(failure, thrown);
        verify(updatePs, times(2)).executeUpdate();
        verify(conn).rollback();
        verify(conn, never()).commit();
        assertFalse(output().contains("successful"));
    }

    // =====================================================================
    // transactionHistory
    // =====================================================================

    record TxnRow(int id, long account, String type, double amount, String entry, String reference) {
    }

    private static TxnRow txn(int id, String type, double amount, String entry) {
        return new TxnRow(id, ACC_A, type, amount, entry, "REF-" + id);
    }

    static Stream<Arguments> historyScenarios() {
        return Stream.of(
                // rows, deposited, withdrawn, transferred out, transferred in, count
                Arguments.of(List.<TxnRow>of(), 0.0, 0.0, 0.0, 0.0, 0),
                Arguments.of(
                        List.of(txn(1, "DEPOSIT", 500.0, "CREDIT"), txn(2, "DEPOSIT", 250.5, "CREDIT")),
                        750.5, 0.0, 0.0, 0.0, 2),
                Arguments.of(
                        List.of(txn(1, "TRANSFER", 50.0, "DEBIT"), txn(2, "TRANSFER", 25.0, "CREDIT")),
                        0.0, 0.0, 50.0, 25.0, 2),
                Arguments.of(
                        List.of(txn(1, "DEPOSIT", 500.0, "CREDIT"),
                                txn(2, "WITHDRAWAL", 100.0, "DEBIT"),
                                txn(3, "TRANSFER", 50.0, "DEBIT"),
                                txn(4, "TRANSFER", 25.0, "CREDIT")),
                        500.0, 100.0, 50.0, 25.0, 4));
    }

    @ParameterizedTest(name = "{5} transaction(s): deposited {1}, withdrawn {2}, out {3}, in {4}")
    @MethodSource("historyScenarios")
    @DisplayName("transactionHistory prints every row and correct stream-based totals")
    void transactionHistory_printsRowsAndSummary(List<TxnRow> rows, double deposited, double withdrawn,
            double transferredOut, double transferredIn, int count) throws Exception {
        stubAccountLookups(current(ACC_A, 0.0));
        stubHistory(rows);

        bankingOperations.transactionHistory();

        String printed = output();
        assertTrue(printed.contains("TRANSACTION SUMMARY"));
        assertTrue(printed.contains("Total amount deposited: " + deposited));
        assertTrue(printed.contains("Total amount withdrawn: " + withdrawn));
        assertTrue(printed.contains("Total amount transferred to other accounts: " + transferredOut));
        assertTrue(printed.contains("Total amount transferred in from other accounts: " + transferredIn));
        for (TxnRow row : rows) {
            assertTrue(printed.contains(row.reference()), "missing " + row.reference());
        }
        verify(historyPs).setLong(1, ACC_A);
    }

    @Test
    @Tag("known-defect")
    @DisplayName("transactionHistory: the summary counts all transactions, so it must not say 'transfers'")
    void transactionHistory_summaryLabelsCountAsTransactions() throws Exception {
        stubAccountLookups(current(ACC_A, 0.0));
        stubHistory(List.of(txn(1, "DEPOSIT", 10.0, "CREDIT"),
                txn(2, "WITHDRAWAL", 5.0, "DEBIT"),
                txn(3, "TRANSFER", 1.0, "DEBIT")));

        bankingOperations.transactionHistory();

        assertTrue(output().contains("3 transactions"));
    }

    @Test
    @DisplayName("transactionHistory: history query failure propagates")
    void transactionHistory_queryFailure_propagates() throws Exception {
        stubAccountLookups(current(ACC_A, 0.0));
        when(historyPs.executeQuery()).thenThrow(new SQLException("query failed"));

        assertThrows(SQLException.class, () -> bankingOperations.transactionHistory());
    }

    // =====================================================================
    // Helpers
    // =====================================================================

    record AccountRow(long number, int customerId, String type, double balance) {
    }

    private static AccountRow savings(long number, double balance) {
        return new AccountRow(number, 1, "Savings", balance);
    }

    private static AccountRow current(long number, double balance) {
        return new AccountRow(number, 1, "Current", balance);
    }

    private static AccountRow row(String type, long number, double balance) {
        return "Savings".equals(type) ? savings(number, balance) : current(number, balance);
    }

    private String output() {
        return outContent.toString();
    }

    private static <T> void thenReturnAll(OngoingStubbing<T> stub, List<T> values) {
        OngoingStubbing<T> current = stub;
        for (T value : values) {
            current = current.thenReturn(value);
        }
    }

    /** Each argument is the result of one getAccount() call, in call order. null means "not found". */
    private void stubAccountLookups(AccountRow... rows) throws SQLException {
        List<Boolean> found = new ArrayList<>();
        List<AccountRow> present = new ArrayList<>();
        for (AccountRow r : rows) {
            found.add(r != null);
            if (r != null) {
                present.add(r);
            }
        }
        thenReturnAll(when(accountRs.next()), found);
        if (!present.isEmpty()) {
            thenReturnAll(when(accountRs.getLong("account_number")),
                    present.stream().map(AccountRow::number).collect(Collectors.toList()));
            thenReturnAll(when(accountRs.getInt("customer_id")),
                    present.stream().map(AccountRow::customerId).collect(Collectors.toList()));
            thenReturnAll(when(accountRs.getString("account_type")),
                    present.stream().map(AccountRow::type).collect(Collectors.toList()));
            thenReturnAll(when(accountRs.getDouble("balance")),
                    present.stream().map(AccountRow::balance).collect(Collectors.toList()));
        }
    }

    private void stubCustomerFound(int id) throws SQLException {
        when(customerRs.next()).thenReturn(true);
        when(customerRs.getInt("customer_id")).thenReturn(id);
        when(customerRs.getString("customer_name")).thenReturn("Alice Smith");
        when(customerRs.getString("email")).thenReturn("alice@example.com");
        when(customerRs.getString("phone")).thenReturn("5551234567");
    }

    private void stubHistory(List<TxnRow> rows) throws SQLException {
        List<Boolean> next = new ArrayList<>();
        rows.forEach(r -> next.add(true));
        next.add(false);
        thenReturnAll(when(historyRs.next()), next);
        if (!rows.isEmpty()) {
            thenReturnAll(when(historyRs.getInt("transaction_id")),
                    rows.stream().map(TxnRow::id).collect(Collectors.toList()));
            thenReturnAll(when(historyRs.getLong("account_number")),
                    rows.stream().map(TxnRow::account).collect(Collectors.toList()));
            thenReturnAll(when(historyRs.getString("transaction_type")),
                    rows.stream().map(TxnRow::type).collect(Collectors.toList()));
            thenReturnAll(when(historyRs.getDouble("amount")),
                    rows.stream().map(TxnRow::amount).collect(Collectors.toList()));
            thenReturnAll(when(historyRs.getString("entry_type")),
                    rows.stream().map(TxnRow::entry).collect(Collectors.toList()));
            thenReturnAll(when(historyRs.getString("transaction_reference")),
                    rows.stream().map(TxnRow::reference).collect(Collectors.toList()));
        }
    }

    private void stubAmount(double amount) {
        input.when(() -> InputUtility.readPositiveAmount(anyString())).thenReturn(amount);
    }

    private void stubAccountNumberInputs(long first, long... more) {
        OngoingStubbing<Long> stub = input.when(() -> InputUtility.readLong(anyString()));
        stub = stub.thenReturn(first);
        for (long next : more) {
            stub = stub.thenReturn(next);
        }
    }

    private List<Double> doubles(PreparedStatement ps, int index) throws SQLException {
        ArgumentCaptor<Double> captor = ArgumentCaptor.forClass(Double.class);
        verify(ps, atLeastOnce()).setDouble(eq(index), captor.capture());
        return captor.getAllValues();
    }

    private List<Long> longs(PreparedStatement ps, int index) throws SQLException {
        ArgumentCaptor<Long> captor = ArgumentCaptor.forClass(Long.class);
        verify(ps, atLeastOnce()).setLong(eq(index), captor.capture());
        return captor.getAllValues();
    }

    private List<String> strings(PreparedStatement ps, int index) throws SQLException {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(ps, atLeastOnce()).setString(eq(index), captor.capture());
        return captor.getAllValues();
    }

    private List<Timestamp> timestamps(PreparedStatement ps, int index) throws SQLException {
        ArgumentCaptor<Timestamp> captor = ArgumentCaptor.forClass(Timestamp.class);
        verify(ps, atLeastOnce()).setTimestamp(eq(index), captor.capture());
        return captor.getAllValues();
    }

    /** Maps account number -> balance change from the UPDATE statements, whatever order they ran in. */
    private Map<Long, Double> balanceDeltas(int expectedUpdates) throws SQLException {
        ArgumentCaptor<Double> amounts = ArgumentCaptor.forClass(Double.class);
        ArgumentCaptor<Long> accounts = ArgumentCaptor.forClass(Long.class);
        verify(updatePs, times(expectedUpdates)).setDouble(eq(1), amounts.capture());
        verify(updatePs, times(expectedUpdates)).setLong(eq(2), accounts.capture());
        Map<Long, Double> deltas = new HashMap<>();
        for (int i = 0; i < expectedUpdates; i++) {
            deltas.put(accounts.getAllValues().get(i), amounts.getAllValues().get(i));
        }
        return deltas;
    }
}