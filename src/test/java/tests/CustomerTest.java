package tests;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.MockitoAnnotations.openMocks;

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

import com.banking.model.Customer;



@ExtendWith(MockitoExtension.class)
class CustomerTest {

    @Mock
    private Customer mockedCustomer;

    @InjectMocks
    private Customer customer;

    private AutoCloseable mocks;

    @BeforeAll
    static void beforeAll() {
        // Executed once before any test in this class.
    }

    @BeforeEach
    void setUp() {
        mocks = org.mockito.MockitoAnnotations.openMocks(this);
        customer = new Customer();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (mocks != null) {
            mocks.close();
        }
    }

    @AfterAll
    static void afterAll() {
        // Executed once after all tests in this class.
    }

    @Test
    void noArgumentConstructorShouldInitializeIdToZeroAndStringsToNull() {
        assertEquals(0, customer.getCustomerId());
        assertNull(customer.getCustomerName());
        assertNull(customer.getCustomerEmail());
        assertNull(customer.getCustomerPhone());
    }

    @ParameterizedTest
    @MethodSource("validCustomerArguments")
    void parameterizedConstructorShouldAssignAllValues(
            String name,
            String email,
            String phone,
            int id) {

        Customer constructed = new Customer(name, email, phone);
        constructed.setCustomerId(id);

        assertEquals(name, constructed.getCustomerName());
        assertEquals(email, constructed.getCustomerEmail());
        assertEquals(phone, constructed.getCustomerPhone());
        assertEquals(id, constructed.getCustomerId());
    }

    static Stream<Arguments> validCustomerArguments() {
        return Stream.of(
            Arguments.of("John Doe", "john@example.com", "9876543210", 1),
            Arguments.of("O'Connor 李", "unicode@example.com", "+1 (555) 123-4567", 100),
            Arguments.of("  ", "invalid-email", "", Integer.MAX_VALUE),
            Arguments.of("", "", "---", Integer.MIN_VALUE)
        );
    }

    @ParameterizedTest
    @MethodSource("nullConstructorArguments")
    void parameterizedConstructorShouldPreserveNullValues(
            String name,
            String email,
            String phone) {

        Customer constructed = new Customer(name, email, phone);

        assertEquals(name, constructed.getCustomerName());
        assertEquals(email, constructed.getCustomerEmail());
        assertEquals(phone, constructed.getCustomerPhone());
    }

    static Stream<Arguments> nullConstructorArguments() {
        return Stream.of(
            Arguments.of(null, null, null),
            Arguments.of(null, "a@example.com", "123"),
            Arguments.of("John", null, "123"),
            Arguments.of("John", "a@example.com", null)
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        " ",
        "\t",
        "\n",
        "A",
        "客户姓名",
        " O'Connor ",
        "José María"
    })
    void nameSetterShouldStoreAnyStringWithoutModification(String name) {
        customer.setCustomerName(name);
        assertEquals(name, customer.getCustomerName());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        " ",
        "plainaddress",
        "invalid-email",
        "user@example",
        "user@example.com",
        " üser@例子.公司 ",
        "first.last+tag@sub.example.co.uk"
    })
    void emailSetterShouldStoreAnyStringWithoutModification(String email) {
        customer.setCustomerEmail(email);
        assertEquals(email, customer.getCustomerEmail());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
        " ",
        "\t",
        "123",
        "abcdefghij",
        "+1 (555) 123-4567",
        "020 1234 5678",
        "Phone;ext=123",
        "+91-9876543210"
    })
    void phoneSetterShouldStoreAnyStringWithoutModification(String phone) {
        customer.setCustomerPhone(phone);
        assertEquals(phone, customer.getCustomerPhone());
    }

    @ParameterizedTest
    @ValueSource(ints = {
        Integer.MIN_VALUE,
        -100,
        -1,
        0,
        1,
        100,
        Integer.MAX_VALUE
    })
    void idSetterShouldStoreAnyIntegerBoundaryOrOrdinaryValue(int id) {
        customer.setCustomerId(id);
        assertEquals(id, customer.getCustomerId());
    }

    @Test
    void settersShouldReplacePreviouslyStoredValues() {
        customer.setCustomerName("Initial");
        customer.setCustomerEmail("initial@example.com");
        customer.setCustomerPhone("111");
        customer.setCustomerId(1);

        customer.setCustomerName("Updated");
        customer.setCustomerEmail("updated@example.com");
        customer.setCustomerPhone("999");
        customer.setCustomerId(2);

        assertEquals("Updated", customer.getCustomerName());
        assertEquals("updated@example.com", customer.getCustomerEmail());
        assertEquals("999", customer.getCustomerPhone());
        assertEquals(2, customer.getCustomerId());
    }

    @Test
    void settersShouldAllowNullValues() {
        customer.setCustomerName(null);
        customer.setCustomerEmail(null);
        customer.setCustomerPhone(null);

        assertNull(customer.getCustomerName());
        assertNull(customer.getCustomerEmail());
        assertNull(customer.getCustomerPhone());
    }

    @Test
    void toStringShouldIncludeIdNameEmailAndPhone() {
        customer.setCustomerId(42);
        customer.setCustomerName("Alice");
        customer.setCustomerEmail("alice@example.com");
        customer.setCustomerPhone("9876543210");

        assertEquals(
            "Customer 42 [Name: Alice, Email: alice@example.com, Phone: 9876543210]",
            customer.toString()
        );
    }

    @Test
    void toStringShouldRepresentDefaultValues() {
        assertEquals(
            "Customer 0 [Name: null, Email: null, Phone: null]",
            customer.toString()
        );
    }

    @Test
    void toStringShouldDisplayNegativeIdAndSpecialCharacters() {
        customer.setCustomerId(-1);
        customer.setCustomerName("José 李");
        customer.setCustomerEmail("a+b@例子.公司");
        customer.setCustomerPhone("+1 (555) x-123");

        assertEquals(
            "Customer -1 [Name: José 李, Email: a+b@例子.公司, Phone: +1 (555) x-123]",
            customer.toString()
        );
    }

    @Test
    void mockitoShouldVerifyCustomerSetterCalls() {
        mockedCustomer.setCustomerName("Mock Name");
        mockedCustomer.setCustomerEmail("mock@example.com");
        mockedCustomer.setCustomerPhone("555");
        mockedCustomer.setCustomerId(7);

        verify(mockedCustomer).setCustomerName("Mock Name");
        verify(mockedCustomer).setCustomerEmail("mock@example.com");
        verify(mockedCustomer).setCustomerPhone("555");
        verify(mockedCustomer).setCustomerId(7);
    }

    @Test
    void mockitoShouldConfigureAndReadMockValues() {
        when(mockedCustomer.getCustomerName()).thenReturn("Mock Name");
        when(mockedCustomer.getCustomerEmail()).thenReturn("mock@example.com");
        when(mockedCustomer.getCustomerPhone()).thenReturn("555");
        when(mockedCustomer.getCustomerId()).thenReturn(7);

        assertEquals("Mock Name", mockedCustomer.getCustomerName());
        assertEquals("mock@example.com", mockedCustomer.getCustomerEmail());
        assertEquals("555", mockedCustomer.getCustomerPhone());
        assertEquals(7, mockedCustomer.getCustomerId());
    }

    @Test
    void mockedToStringShouldReturnConfiguredRepresentation() {
        when(mockedCustomer.toString()).thenReturn(
            "Customer 7 [Name: Mock Name, Email: mock@example.com, Phone: 555]"
        );

        assertEquals(
            "Customer 7 [Name: Mock Name, Email: mock@example.com, Phone: 555]",
            mockedCustomer.toString()
        );
    }
}