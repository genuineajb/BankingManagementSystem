package tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.banking.model.Customer;

/**
 * Unit tests for Customer (JUnit 5 + Mockito only).
 *
 * Customer is a plain data holder: it performs NO validation, trimming or normalization. Validation
 * lives in InputUtility, so several tests deliberately document that "bad" values are stored as-is.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("Customer")
class CustomerTest {

    private static final String NAME = "Alice Smith";
    private static final String EMAIL = "alice@example.com";
    private static final String PHONE = "5551234567";
    private static final int ID = 7;

    private static String longText;

    private Customer customer;

    /** Biggest constructor is used; with no matching mocks, Mockito passes null for each String. */
    @InjectMocks
    private Customer injectedCustomer;

    /** Real methods run, but every call is recorded so we can verify who called what. */
    @Mock(answer = Answers.CALLS_REAL_METHODS)
    private Customer partialCustomer;

    // =====================================================================
    // Lifecycle
    // =====================================================================

    @BeforeAll
    static void buildSharedFixtures() {
        longText = "x".repeat(10_000);
    }

    @AfterAll
    static void releaseSharedFixtures() {
        longText = null;
    }

    @BeforeEach
    void setUp() {
        customer = new Customer(NAME, EMAIL, PHONE);
        customer.setCustomerId(ID);
    }

    @AfterEach
    void tearDown() {
        customer = null;
    }

    // =====================================================================
    // Shared argument sources
    // =====================================================================

    /** name, email, phone triples covering normal, empty, null, odd and hostile values. */
    static Stream<Arguments> stringTriples() {
        return Stream.of(
                Arguments.of("Alice Smith", "alice@example.com", "5551234567"),
                Arguments.of("O'Brien", "a+b@sub.example.co.uk", "+1 (555) 123-4567"),
                Arguments.of("Jean-Luc", "UPPER@EXAMPLE.COM", "555-123-4567"),
                Arguments.of("", "", ""),
                Arguments.of(" ", "  ", "   "),
                Arguments.of(null, null, null),
                Arguments.of(null, EMAIL, PHONE),
                Arguments.of(NAME, null, PHONE),
                Arguments.of(NAME, EMAIL, null),
                Arguments.of("  padded  ", "  padded@example.com  ", "  5551234567  "),
                Arguments.of("Zo\u00eb M\u00fcller", "\u00fcser@\u4f8b\u3048.jp", "\uFF15\uFF15\uFF15"),
                Arguments.of("\u5f20\u4f1f", "x@y.z", "000"),
                Arguments.of("Jo\uD83D\uDE00hn", "emoji\uD83D\uDCB0@example.com", "+\u0661\u0662\u0663"),
                Arguments.of("Line1\nLine2", "tab\there@example.com", "555\r\n1234"),
                Arguments.of("Robert'); DROP TABLE customers;--", "'; DROP TABLE x;--@example.com", "1; DELETE"),
                Arguments.of("<script>alert(1)</script>", "<b>@example.com", "<i>5551234567</i>"),
                Arguments.of("null", "NULL", "undefined"),
                Arguments.of("a\u0000b", "c\u0000d@example.com", "\u0000"));
    }

    static Stream<Arguments> toStringCases() {
        return Stream.of(
                Arguments.of(1, "Alice Smith", "alice@example.com", "5551234567",
                        "Customer 1 [Name: Alice Smith, Email: alice@example.com, Phone: 5551234567]"),
                Arguments.of(0, null, null, null,
                        "Customer 0 [Name: null, Email: null, Phone: null]"),
                Arguments.of(-1, "", "", "",
                        "Customer -1 [Name: , Email: , Phone: ]"),
                Arguments.of(Integer.MAX_VALUE, "O'Brien", "a+b@x.io", "+1 (555) 123-4567",
                        "Customer 2147483647 [Name: O'Brien, Email: a+b@x.io, Phone: +1 (555) 123-4567]"),
                Arguments.of(Integer.MIN_VALUE, "Zo\u00eb \uD83D\uDCB0", "\u00fc@x.io", "\uFF15",
                        "Customer -2147483648 [Name: Zo\u00eb \uD83D\uDCB0, Email: \u00fc@x.io, Phone: \uFF15]"),
                Arguments.of(3, "Line1\nLine2", "e@x.io", "123",
                        "Customer 3 [Name: Line1\nLine2, Email: e@x.io, Phone: 123]"),
                Arguments.of(4, "Bob [Admin], Phone: 1", "e@x.io", "123",
                        "Customer 4 [Name: Bob [Admin], Phone: 1, Email: e@x.io, Phone: 123]"),
                Arguments.of(5, "  spaced  ", "  e@x.io  ", "  123  ",
                        "Customer 5 [Name:   spaced  , Email:   e@x.io  , Phone:   123  ]"),
                Arguments.of(6, "null", "null", "null",
                        "Customer 6 [Name: null, Email: null, Phone: null]"));
    }

    // =====================================================================
    // Constructors
    // =====================================================================

    @Test
    @DisplayName("no-arg constructor leaves every field at its default")
    void noArgConstructor_leavesDefaults() {
        Customer blank = new Customer();

        assertNull(blank.getCustomerName());
        assertNull(blank.getCustomerEmail());
        assertNull(blank.getCustomerPhone());
        assertEquals(0, blank.getCustomerId());
    }

    @ParameterizedTest(name = "[{index}] name={0}, email={1}, phone={2}")
    @MethodSource("stringTriples")
    @DisplayName("three-arg constructor stores exactly what it is given, with no trimming or validation")
    void threeArgConstructor_storesArgumentsUnchanged(String name, String email, String phone) {
        Customer created = new Customer(name, email, phone);

        assertEquals(name, created.getCustomerName());
        assertEquals(email, created.getCustomerEmail());
        assertEquals(phone, created.getCustomerPhone());
    }

    @ParameterizedTest(name = "[{index}] id stays 0 for name={0}")
    @MethodSource("stringTriples")
    @DisplayName("three-arg constructor never assigns an id (the database does that)")
    void threeArgConstructor_leavesIdAtZero(String name, String email, String phone) {
        assertEquals(0, new Customer(name, email, phone).getCustomerId());
    }

    @Test
    @DisplayName("three-arg constructor keeps the very same String references")
    void threeArgConstructor_keepsReferences() {
        String name = new String("Alice");
        String email = new String("a@b.co");
        String phone = new String("5551234567");

        Customer created = new Customer(name, email, phone);

        assertSame(name, created.getCustomerName());
        assertSame(email, created.getCustomerEmail());
        assertSame(phone, created.getCustomerPhone());
    }

    @Test
    @DisplayName("three-arg constructor accepts very long strings")
    void threeArgConstructor_acceptsVeryLongStrings() {
        Customer created = new Customer(longText, longText, longText);

        assertEquals(10_000, created.getCustomerName().length());
        assertEquals(10_000, created.getCustomerEmail().length());
        assertEquals(10_000, created.getCustomerPhone().length());
    }

    @Test
    @DisplayName("argument order is name, email, phone")
    void threeArgConstructor_argumentOrder() {
        Customer created = new Customer("N", "E", "P");

        assertEquals("N", created.getCustomerName());
        assertEquals("E", created.getCustomerEmail());
        assertEquals("P", created.getCustomerPhone());
    }

    @Test
    @DisplayName("@InjectMocks: with no collaborators to inject, the biggest constructor receives nulls")
    void injectMocks_buildsCustomerWithNullArguments() {
        assertNotNull(injectedCustomer);
        assertNull(injectedCustomer.getCustomerName());
        assertNull(injectedCustomer.getCustomerEmail());
        assertNull(injectedCustomer.getCustomerPhone());
        assertEquals(0, injectedCustomer.getCustomerId());
    }

    // =====================================================================
    // customerName
    // =====================================================================

    @ParameterizedTest(name = "[{index}] name ''{0}''")
    @NullAndEmptySource
    @ValueSource(strings = {"Alice", "  ", "\t", "\n", "  padded  ", "O'Brien", "Mary-Jane", "Jean Luc Picard",
            "Zo\u00eb", "\u5f20\u4f1f", "Jo\uD83D\uDE00hn", "John3", "12345", "!@#$%^&*()", "a\u0000b",
            "Robert'); DROP TABLE customers;--", "<script>alert(1)</script>", "A", "null"})
    @DisplayName("setCustomerName / getCustomerName round-trip any string, including null (no validation)")
    void name_roundTrips(String value) {
        customer.setCustomerName(value);

        assertEquals(value, customer.getCustomerName());
    }

    @Test
    void name_acceptsVeryLongString() {
        customer.setCustomerName(longText);

        assertEquals(longText, customer.getCustomerName());
    }

    @Test
    @DisplayName("name can be overwritten and cleared back to null")
    void name_canBeOverwrittenAndCleared() {
        customer.setCustomerName("First");
        customer.setCustomerName("Second");
        assertEquals("Second", customer.getCustomerName());

        customer.setCustomerName(null);
        assertNull(customer.getCustomerName());
    }

    @Test
    @DisplayName("name getter returns the same reference that was set")
    void name_getterReturnsSameReference() {
        String value = new String("Alice");

        customer.setCustomerName(value);

        assertSame(value, customer.getCustomerName());
    }

    @Test
    @DisplayName("name getter is repeatable and side-effect free")
    void name_getterIsRepeatable() {
        assertEquals(customer.getCustomerName(), customer.getCustomerName());
        assertEquals(NAME, customer.getCustomerName());
    }

    // =====================================================================
    // customerEmail
    // =====================================================================

    @ParameterizedTest(name = "[{index}] email ''{0}''")
    @NullAndEmptySource
    @ValueSource(strings = {"alice@example.com", "  ", "\t", "  padded@example.com  ", "UPPER@EXAMPLE.COM",
            "a+tag@sub.example.co.uk", "not-an-email", "@", "user@", "@example.com", "user@@example.com",
            "\u00fcser@\u4f8b\u3048.jp", "emoji\uD83D\uDCB0@example.com", "'; DROP TABLE x;--@example.com",
            "<b>@example.com", "a\u0000b@example.com", "x@y.z"})
    @DisplayName("setCustomerEmail / getCustomerEmail round-trip any string, including malformed ones (no validation)")
    void email_roundTrips(String value) {
        customer.setCustomerEmail(value);

        assertEquals(value, customer.getCustomerEmail());
    }

    @Test
    void email_acceptsVeryLongString() {
        customer.setCustomerEmail(longText);

        assertEquals(longText, customer.getCustomerEmail());
    }

    @Test
    @DisplayName("email can be overwritten and cleared back to null")
    void email_canBeOverwrittenAndCleared() {
        customer.setCustomerEmail("a@b.co");
        customer.setCustomerEmail("c@d.co");
        assertEquals("c@d.co", customer.getCustomerEmail());

        customer.setCustomerEmail(null);
        assertNull(customer.getCustomerEmail());
    }

    @Test
    @DisplayName("email is stored case-sensitively (no normalisation)")
    void email_caseIsPreserved() {
        customer.setCustomerEmail("MiXeD@Example.COM");

        assertEquals("MiXeD@Example.COM", customer.getCustomerEmail());
        assertNotEquals("mixed@example.com", customer.getCustomerEmail());
    }

    // =====================================================================
    // customerPhone
    // =====================================================================

    @ParameterizedTest(name = "[{index}] phone ''{0}''")
    @NullAndEmptySource
    @ValueSource(strings = {"5551234567", "  ", "+1 (555) 123-4567", "555-123-4567", "  5551234567  ",
            "0000000000", "123", "12345678901234567890", "abc", "555.123.4567", "\uFF15\uFF15\uFF15",
            "+\u0661\u0662\u0663", "5551234567; DELETE", "<i>1</i>", "\u0000", "555\r\n1234"})
    @DisplayName("setCustomerPhone / getCustomerPhone round-trip any string, including non-numeric (no validation)")
    void phone_roundTrips(String value) {
        customer.setCustomerPhone(value);

        assertEquals(value, customer.getCustomerPhone());
    }

    @Test
    void phone_acceptsVeryLongString() {
        customer.setCustomerPhone(longText);

        assertEquals(longText, customer.getCustomerPhone());
    }

    @Test
    @DisplayName("phone can be overwritten and cleared back to null")
    void phone_canBeOverwrittenAndCleared() {
        customer.setCustomerPhone("111");
        customer.setCustomerPhone("222");
        assertEquals("222", customer.getCustomerPhone());

        customer.setCustomerPhone(null);
        assertNull(customer.getCustomerPhone());
    }

    @Test
    @DisplayName("phone keeps leading zeros and formatting (it is a String, not a number)")
    void phone_preservesLeadingZerosAndFormatting() {
        customer.setCustomerPhone("007-0042");

        assertEquals("007-0042", customer.getCustomerPhone());
    }

    // =====================================================================
    // customerId
    // =====================================================================

    @ParameterizedTest(name = "[{index}] id {0}")
    @ValueSource(ints = {Integer.MIN_VALUE, -1_000_000, -1, 0, 1, 2, 7, 42, 99_999, 1_000_000, Integer.MAX_VALUE - 1,
            Integer.MAX_VALUE})
    @DisplayName("setCustomerId / getCustomerId round-trip every int, including negatives and extremes")
    void id_roundTrips(int value) {
        customer.setCustomerId(value);

        assertEquals(value, customer.getCustomerId());
    }

    @Test
    @DisplayName("id can be overwritten and reset to 0")
    void id_canBeOverwrittenAndReset() {
        customer.setCustomerId(100);
        customer.setCustomerId(200);
        assertEquals(200, customer.getCustomerId());

        customer.setCustomerId(0);
        assertEquals(0, customer.getCustomerId());
    }

    @Test
    @DisplayName("a new customer has id 0, which means 'not yet saved'")
    void id_defaultsToZeroUntilAssigned() {
        assertEquals(0, new Customer(NAME, EMAIL, PHONE).getCustomerId());
    }

    // =====================================================================
    // Independence of fields and instances
    // =====================================================================

    @ParameterizedTest(name = "[{index}] changing {0} leaves the other fields alone")
    @ValueSource(strings = {"name", "email", "phone", "id"})
    void setters_doNotAffectOtherFields(String changed) {
        switch (changed) {
            case "name":
                customer.setCustomerName("Changed");
                break;
            case "email":
                customer.setCustomerEmail("changed@example.com");
                break;
            case "phone":
                customer.setCustomerPhone("0000000000");
                break;
            default:
                customer.setCustomerId(999);
                break;
        }

        assertEquals("name".equals(changed) ? "Changed" : NAME, customer.getCustomerName());
        assertEquals("email".equals(changed) ? "changed@example.com" : EMAIL, customer.getCustomerEmail());
        assertEquals("phone".equals(changed) ? "0000000000" : PHONE, customer.getCustomerPhone());
        assertEquals("id".equals(changed) ? 999 : ID, customer.getCustomerId());
    }

    @Test
    @DisplayName("instances share no state (no static fields)")
    void instances_areIndependent() {
        Customer other = new Customer("Bob", "bob@example.com", "1112223333");
        other.setCustomerId(8);

        customer.setCustomerName("Changed");
        customer.setCustomerId(1);

        assertEquals("Bob", other.getCustomerName());
        assertEquals("bob@example.com", other.getCustomerEmail());
        assertEquals("1112223333", other.getCustomerPhone());
        assertEquals(8, other.getCustomerId());
    }

    @Test
    @DisplayName("setting the same values again changes nothing")
    void setters_areIdempotent() {
        customer.setCustomerName(NAME);
        customer.setCustomerEmail(EMAIL);
        customer.setCustomerPhone(PHONE);
        customer.setCustomerId(ID);

        assertEquals(new Customer(NAME, EMAIL, PHONE).toString().replace("Customer 0", "Customer " + ID),
                customer.toString());
    }

    // =====================================================================
    // toString
    // =====================================================================

    @ParameterizedTest(name = "[{index}] {4}")
    @MethodSource("toStringCases")
    @DisplayName("toString prints id, name, email and phone in the documented format")
    void toString_matchesFormat(int id, String name, String email, String phone, String expected) {
        Customer subject = new Customer(name, email, phone);
        subject.setCustomerId(id);

        assertEquals(expected, subject.toString());
    }

    @Test
    @DisplayName("toString on a blank customer shows defaults and does not throw")
    void toString_blankCustomer() {
        Customer blank = new Customer();

        assertDoesNotThrow(blank::toString);
        assertEquals("Customer 0 [Name: null, Email: null, Phone: null]", blank.toString());
    }

    @Test
    @DisplayName("toString reflects later changes")
    void toString_reflectsUpdates() {
        String before = customer.toString();

        customer.setCustomerName("Changed");

        assertNotEquals(before, customer.toString());
        assertTrue(customer.toString().contains("Name: Changed"));
    }

    @Test
    @DisplayName("toString is deterministic and does not modify the customer")
    void toString_isDeterministicAndReadOnly() {
        String first = customer.toString();
        String second = customer.toString();

        assertEquals(first, second);
        assertEquals(NAME, customer.getCustomerName());
        assertEquals(EMAIL, customer.getCustomerEmail());
        assertEquals(PHONE, customer.getCustomerPhone());
        assertEquals(ID, customer.getCustomerId());
    }

    @Test
    @DisplayName("toString handles very long fields")
    void toString_longFields() {
        Customer subject = new Customer(longText, longText, longText);

        String printed = subject.toString();

        assertTrue(printed.startsWith("Customer 0 [Name: x"));
        assertTrue(printed.endsWith("x]"));
        assertEquals("Customer 0 [Name: ".length() + 10_000 + ", Email: ".length() + 10_000
                + ", Phone: ".length() + 10_000 + "]".length(), printed.length());
    }

    @Test
    @DisplayName("Mockito: toString reads the fields directly, never through getters or setters")
    void toString_doesNotCallGettersOrSetters() {
        partialCustomer.setCustomerName(NAME);
        partialCustomer.setCustomerEmail(EMAIL);
        partialCustomer.setCustomerPhone(PHONE);
        partialCustomer.setCustomerId(ID);

        String printed = partialCustomer.toString();

        assertEquals("Customer 7 [Name: Alice Smith, Email: alice@example.com, Phone: 5551234567]", printed);
        verify(partialCustomer, never()).getCustomerName();
        verify(partialCustomer, never()).getCustomerEmail();
        verify(partialCustomer, never()).getCustomerPhone();
        verify(partialCustomer, never()).getCustomerId();
        verify(partialCustomer, times(1)).setCustomerName(NAME);
        verify(partialCustomer, times(1)).setCustomerEmail(EMAIL);
        verify(partialCustomer, times(1)).setCustomerPhone(PHONE);
        verify(partialCustomer, times(1)).setCustomerId(ID);
    }

    @Test
    @DisplayName("Mockito: getters are pure reads and never trigger any setter")
    void getters_doNotCallSetters() {
        partialCustomer.setCustomerName(NAME);
        clearInvocations(partialCustomer);

        partialCustomer.getCustomerName();
        partialCustomer.getCustomerEmail();
        partialCustomer.getCustomerPhone();
        partialCustomer.getCustomerId();

        verify(partialCustomer, never()).setCustomerName(any());
        verify(partialCustomer, never()).setCustomerEmail(any());
        verify(partialCustomer, never()).setCustomerPhone(any());
        verify(partialCustomer, never()).setCustomerId(anyInt());
    }

    // =====================================================================
    // Object identity (equals / hashCode are NOT overridden)
    // =====================================================================

    @Test
    @DisplayName("two customers with identical data are not equal: equals/hashCode are not overridden")
    void equality_isByIdentity() {
        Customer twinA = new Customer(NAME, EMAIL, PHONE);
        Customer twinB = new Customer(NAME, EMAIL, PHONE);

        assertEquals(twinA, twinA);
        assertNotEquals(twinA, twinB);
        assertNotEquals(null, twinA);
        assertNotEquals("Customer 0 [Name: Alice Smith, Email: alice@example.com, Phone: 5551234567]", twinA);
    }

    @Test
    @DisplayName("hashCode is stable for one instance, even after its fields change")
    void hashCode_isStableAcrossMutation() {
        int before = customer.hashCode();

        customer.setCustomerName("Changed");
        customer.setCustomerId(12345);

        assertEquals(before, customer.hashCode());
    }

    @Test
    @DisplayName("hash-based sets treat equal-looking customers as distinct (duplicates must be caught elsewhere)")
    void hashSet_keepsEqualLookingCustomersSeparate() {
        Set<Customer> set = new HashSet<>();

        set.add(new Customer(NAME, EMAIL, PHONE));
        set.add(new Customer(NAME, EMAIL, PHONE));

        assertEquals(2, set.size());
    }

    // =====================================================================
    // Structure: encapsulation required by the spec
    // =====================================================================

    @ParameterizedTest(name = "field {0} is private and of type {1}")
    @CsvSource({
            "customerName, java.lang.String",
            "customerEmail, java.lang.String",
            "customerPhone, java.lang.String",
            "customerId, int"
    })
    @DisplayName("every field is private (encapsulation) and has the expected type")
    void fields_arePrivateWithExpectedTypes(String fieldName, String typeName) throws Exception {
        Field field = Customer.class.getDeclaredField(fieldName);

        assertTrue(Modifier.isPrivate(field.getModifiers()));
        assertFalse(Modifier.isStatic(field.getModifiers()));
        assertEquals(typeName, field.getType().getName());
    }

    @Test
    @DisplayName("Customer declares exactly four fields (no hidden state)")
    void customer_hasExactlyFourFields() {
        assertEquals(4, Customer.class.getDeclaredFields().length);
    }

    @ParameterizedTest(name = "public accessor {0}")
    @CsvSource({
            "getCustomerName, java.lang.String",
            "getCustomerEmail, java.lang.String",
            "getCustomerPhone, java.lang.String",
            "getCustomerId, int"
    })
    void getters_arePublicWithExpectedReturnType(String methodName, String returnType) throws Exception {
        Method method = Customer.class.getMethod(methodName);

        assertTrue(Modifier.isPublic(method.getModifiers()));
        assertEquals(returnType, method.getReturnType().getName());
    }

    @ParameterizedTest(name = "public mutator {0}({1})")
    @CsvSource({
            "setCustomerName, java.lang.String",
            "setCustomerEmail, java.lang.String",
            "setCustomerPhone, java.lang.String",
            "setCustomerId, int"
    })
    void setters_arePublicAndReturnVoid(String methodName, String parameterType) throws Exception {
        Class<?> parameter = "int".equals(parameterType) ? int.class : String.class;

        Method method = Customer.class.getMethod(methodName, parameter);

        assertTrue(Modifier.isPublic(method.getModifiers()));
        assertEquals(void.class, method.getReturnType());
    }

    @Test
    @DisplayName("both public constructors exist (no-arg for ResultSet mapping, three-arg for new customers)")
    void constructors_arePublic() throws Exception {
        Constructor<Customer> noArg = Customer.class.getConstructor();
        Constructor<Customer> threeArg = Customer.class.getConstructor(String.class, String.class, String.class);

        assertTrue(Modifier.isPublic(noArg.getModifiers()));
        assertTrue(Modifier.isPublic(threeArg.getModifiers()));
        assertEquals(2, Customer.class.getDeclaredConstructors().length);
    }

    @Test
    @DisplayName("Customer is a non-final class, so it can be mocked or subclassed")
    void customer_isNotFinal() {
        assertFalse(Modifier.isFinal(Customer.class.getModifiers()));
    }
}