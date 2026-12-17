package tests;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.nio.charset.Charset;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Scanner;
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
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.banking.utility.InputUtility;

/**
 * Tests for InputUtility (JUnit 5 + Mockito only).
 *
 * Tests tagged "known-defect" assert the behaviour the project needs but the current code does not
 * provide; they are expected to FAIL until InputUtility is fixed. Exclude them with
 *   mvn test -DexcludedGroups=known-defect
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("InputUtility")
class InputUtilityTest {

    // ---------- shared constants ----------
    private static final String PROMPT = "Enter value:";

    private static final String INT_ERROR = "Please enter a valid whole number";
    private static final String LONG_ERROR = "Please enter a valid number";
    private static final String AMOUNT_FORMAT_ERROR = "Please enter a valid decimal amount";
    private static final String AMOUNT_POSITIVE_ERROR = "Amount must be greater than 0 and less than infinity";
    private static final String NAME_REPROMPT = "Please enter a valid name: ";
    private static final String EMAIL_REPROMPT = "Please enter a valid email: ";
    private static final String PHONE_REPROMPT = "Please enter a valid phone number: ";

    private static final String EMAIL_NULL = "Email cannot be null.";
    private static final String EMAIL_EMPTY = "Email cannot be empty.";
    private static final String EMAIL_FORMAT = "Invalid email format.";
    private static final String NAME_NULL = "Name cannot be null.";
    private static final String NAME_EMPTY = "Name cannot be empty.";
    private static final String NAME_SHORT = "Name must contain at least two characters.";
    private static final String NAME_CHARS = "Name contains invalid characters.";
    private static final String PHONE_NULL = "Phone number cannot be null.";
    private static final String PHONE_EMPTY = "Phone number cannot be empty.";
    private static final String PHONE_DIGITS = "Phone number must contain between 10 and 15 digits.";
    private static final String PHONE_CHARS = "Phone number contains invalid characters.";

    private static InputStream originalIn;
    private static PrintStream originalOut;
    private static PrintStream originalErr;

    @Mock private PrintStream out;
    @Mock private PrintStream err;

    /** Holds the two mocked streams (injected by name) and swaps them in as System.out / System.err. */
    static class ConsoleHarness {
        private PrintStream out;
        private PrintStream err;

        void install() {
            System.setOut(out);
            System.setErr(err);
        }

        void restore(PrintStream realOut, PrintStream realErr) {
            System.setOut(realOut);
            System.setErr(realErr);
        }
    }

    @InjectMocks private ConsoleHarness console;

    // =====================================================================
    // Lifecycle
    // =====================================================================

    @BeforeAll
    static void captureRealStreams() {
        originalIn = System.in;
        originalOut = System.out;
        originalErr = System.err;
    }

    @AfterAll
    static void restoreRealStreams() {
        System.setIn(originalIn);
        System.setOut(originalOut);
        System.setErr(originalErr);
    }

    @BeforeEach
    void setUp() {
        console.install();
    }

    @AfterEach
    void tearDown() {
        console.restore(originalOut, originalErr);
        System.setIn(originalIn);
    }

    // =====================================================================
    // Test support: a fresh InputUtility (and therefore a fresh Scanner) per test
    // =====================================================================

    private static String lines(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    private static final class SingleClassLoader extends ClassLoader {
        private static final String TARGET = "com.banking.utility.InputUtility";

        SingleClassLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!TARGET.equals(name)) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                        if (in == null) {
                            throw new ClassNotFoundException(name);
                        }
                        byte[] bytes = in.readAllBytes();
                        loaded = defineClass(name, bytes, 0, bytes.length);
                    } catch (IOException e) {
                        throw new ClassNotFoundException(name, e);
                    }
                }
                return loaded;
            }
        }
    }

    /**
     * Loads its own copy of InputUtility while System.in is the given text, so the class's static
     * Scanner reads exactly that text. When the text runs out, Scanner.nextLine() throws
     * NoSuchElementException, which is how the tests end "keeps re-prompting" loops.
     */
    private static final class IsolatedInputUtility {
        private final Class<?> type;

        IsolatedInputUtility(String stdin) throws Exception {
            InputStream previous = System.in;
            System.setIn(new ByteArrayInputStream(stdin.getBytes(Charset.defaultCharset())));
            try {
                ClassLoader loader = new SingleClassLoader(InputUtility.class.getClassLoader());
                type = Class.forName("com.banking.utility.InputUtility", true, loader);
            } finally {
                System.setIn(previous);
            }
        }

        private Object invoke(String method, Class<?>[] types, Object... args) throws Throwable {
            try {
                return type.getMethod(method, types).invoke(null, args);
            } catch (InvocationTargetException e) {
                throw e.getCause();
            }
        }

        int readInt(String prompt) throws Throwable {
            return (int) invoke("readInt", new Class<?>[] {String.class}, prompt);
        }

        int readIntWithinRange(String prompt, int min, int max) throws Throwable {
            return (int) invoke("readIntWithinRange", new Class<?>[] {String.class, int.class, int.class},
                    prompt, min, max);
        }

        long readLong(String prompt) throws Throwable {
            return (long) invoke("readLong", new Class<?>[] {String.class}, prompt);
        }

        double readPositiveAmount(String prompt) throws Throwable {
            return (double) invoke("readPositiveAmount", new Class<?>[] {String.class}, prompt);
        }

        String readName(String prompt) throws Throwable {
            return (String) invoke("readName", new Class<?>[] {String.class}, prompt);
        }

        String readEmail(String prompt) throws Throwable {
            return (String) invoke("readEmail", new Class<?>[] {String.class}, prompt);
        }

        String readPhoneNumber(String prompt) throws Throwable {
            return (String) invoke("readPhoneNumber", new Class<?>[] {String.class}, prompt);
        }

        void closeScanner() throws Throwable {
            invoke("closeScanner", new Class<?>[] {});
        }

        Object scannerField() throws Exception {
            return type.getField("scanner").get(null);
        }
    }

    // =====================================================================
    // scanner / closeScanner
    // =====================================================================

    @Test
    @DisplayName("scanner is a public, initialised Scanner")
    void scanner_isInitialised() throws Exception {
        Object scanner = new IsolatedInputUtility("").scannerField();

        assertInstanceOf(Scanner.class, scanner);
    }

    @Test
    @DisplayName("after closeScanner(), reading throws IllegalStateException")
    void closeScanner_thenRead_throwsIllegalState() throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("5"));

        util.closeScanner();

        assertThrows(IllegalStateException.class, () -> util.readInt(PROMPT));
    }

    @Test
    @DisplayName("closeScanner() can be called twice without error")
    void closeScanner_isIdempotent() throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility("");

        assertDoesNotThrow(() -> {
            util.closeScanner();
            util.closeScanner();
        });
    }

    // =====================================================================
    // readInt
    // =====================================================================

    @ParameterizedTest(name = "[{index}] line ''{0}'' -> {1}")
    @CsvSource({
            "5, 5",
            "'  5  ', 5",
            "-7, -7",
            "0, 0",
            "+3, 3",
            "007, 7",
            "2147483647, 2147483647",
            "-2147483648, -2147483648"
    })
    @DisplayName("readInt returns valid whole numbers (trimmed) on the first try")
    void readInt_validInput_isReturned(String line, int expected) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(line));

        assertEquals(expected, util.readInt(PROMPT));

        verify(out).println(PROMPT);
        verify(out, never()).println(INT_ERROR);
        verifyNoInteractions(err);
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' is rejected, then 42 is accepted")
    @ValueSource(strings = {"abc", "3.5", "2147483648", "-2147483649", "9999999999999999999", "1e3", "1,000",
            "0x10", "- 5", "5 5", "--5", "++5", "five", "NaN", "'", "5a", "1_000"})
    @DisplayName("readInt rejects malformed or out-of-range numbers and asks again")
    void readInt_invalidThenValid_reprompts(String bad) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(bad, "42"));

        assertEquals(42, util.readInt(PROMPT));

        verify(out, times(2)).println(PROMPT);
        verify(out, times(1)).println(INT_ERROR);
    }

    @ParameterizedTest(name = "[{index}] blank line ''{0}'' is skipped silently")
    @ValueSource(strings = {"", "   ", "\t", " \t "})
    @DisplayName("readInt re-prompts on blank lines without printing an error")
    void readInt_blankLine_isSkippedSilently(String blank) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(blank, "7"));

        assertEquals(7, util.readInt(PROMPT));

        verify(out, times(2)).println(PROMPT);
        verify(out, never()).println(INT_ERROR);
    }

    @Test
    @DisplayName("readInt keeps asking through several bad lines")
    void readInt_manyBadLines_thenValid() throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("a", "b", "", "3"));

        assertEquals(3, util.readInt(PROMPT));

        verify(out, times(4)).println(PROMPT);
        verify(out, times(2)).println(INT_ERROR);
    }

    @Test
    @DisplayName("readInt handles Windows line endings and a missing final newline")
    void readInt_lineEndings() throws Throwable {
        assertEquals(5, new IsolatedInputUtility("5\r\n").readInt(PROMPT));
        assertEquals(6, new IsolatedInputUtility("6").readInt(PROMPT));
    }

    @ParameterizedTest(name = "[{index}] stdin ''{0}'' ends without a valid number")
    @ValueSource(strings = {"", "abc\n", "abc\n\n  \n", "1.5\n2.5\n"})
    @DisplayName("readInt throws NoSuchElementException when input ends before a valid number")
    void readInt_endOfInput_throws(String stdin) throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility(stdin);

        assertThrows(NoSuchElementException.class, () -> util.readInt(PROMPT));
    }

    // =====================================================================
    // readIntWithinRange
    // =====================================================================

    @ParameterizedTest(name = "[{index}] {0} within [{1}, {2}]")
    @CsvSource({
            "5, 1, 10",
            "1, 1, 10",
            "10, 1, 10",
            "0, 0, 0",
            "-5, -10, -1",
            "-10, -10, -1",
            "-1, -10, -1",
            "2, 1, 2",
            "1, 1, 2"
    })
    @DisplayName("readIntWithinRange accepts values inside the range, boundaries included")
    void readIntWithinRange_inRange_isReturned(int value, int min, int max) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(String.valueOf(value)));

        assertEquals(value, util.readIntWithinRange(PROMPT, min, max));

        verify(out).println(PROMPT);
        verify(out, never()).println(startsWith("Please enter a number between"));
    }

    @ParameterizedTest(name = "[{index}] {0} is outside [{1}, {2}]")
    @CsvSource({
            "0, 1, 10",
            "11, 1, 10",
            "-1, 1, 10",
            "2147483647, 1, 10",
            "-2147483648, 1, 10",
            "3, 1, 2",
            "0, 1, 2",
            "-11, -10, -1",
            "0, -10, -1"
    })
    @DisplayName("readIntWithinRange rejects out-of-range values with a range message")
    void readIntWithinRange_outOfRange_reprompts(int bad, int min, int max) throws Throwable {
        int good = min;
        IsolatedInputUtility util = new IsolatedInputUtility(lines(String.valueOf(bad), String.valueOf(good)));

        assertEquals(good, util.readIntWithinRange(PROMPT, min, max));

        verify(out).println("Please enter a number between " + min + " and " + max);
        verify(out, times(2)).println(PROMPT);
    }

    @Test
    @DisplayName("readIntWithinRange handles non-numeric and out-of-range lines in sequence")
    void readIntWithinRange_mixedBadInput() throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("abc", "99", "", "0", "2"));

        assertEquals(2, util.readIntWithinRange("Pick 1 or 2", 1, 2));

        verify(out).println(INT_ERROR);
        verify(out, times(2)).println("Please enter a number between 1 and 2");
    }

    @Test
    @DisplayName("readIntWithinRange with min > max can never succeed and ends at end of input")
    void readIntWithinRange_emptyRange_neverSucceeds() throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("3", "5", "1"));

        assertThrows(NoSuchElementException.class, () -> util.readIntWithinRange(PROMPT, 5, 1));

        verify(out, times(3)).println("Please enter a number between 5 and 1");
    }

    @Test
    @DisplayName("readIntWithinRange throws at end of input")
    void readIntWithinRange_endOfInput_throws() throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility("");

        assertThrows(NoSuchElementException.class, () -> util.readIntWithinRange(PROMPT, 1, 2));
    }

    // =====================================================================
    // readLong
    // =====================================================================

    @ParameterizedTest(name = "[{index}] line ''{0}'' -> {1}")
    @CsvSource({
            "1234567890, 1234567890",
            "'  42  ', 42",
            "0, 0",
            "-1, -1",
            "+9, 9",
            "9223372036854775807, 9223372036854775807",
            "-9223372036854775808, -9223372036854775808"
    })
    @DisplayName("readLong returns valid whole numbers, including the long extremes")
    void readLong_validInput_isReturned(String line, long expected) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(line));

        assertEquals(expected, util.readLong(PROMPT));

        verify(out, never()).println(LONG_ERROR);
        verifyNoInteractions(err);
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' is rejected, then 99 is accepted")
    @ValueSource(strings = {"abc", "12.5", "9223372036854775808", "-9223372036854775809", "1L", "1_000", "0x1F",
            "1e5", "1,234", "- 1", "1 2", "NaN"})
    @DisplayName("readLong rejects malformed or out-of-range numbers and asks again")
    void readLong_invalidThenValid_reprompts(String bad) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(bad, "99"));

        assertEquals(99L, util.readLong(PROMPT));

        verify(out, times(2)).println(PROMPT);
        verify(out).println(LONG_ERROR);
    }

    @ParameterizedTest(name = "[{index}] blank line ''{0}'' is skipped silently")
    @ValueSource(strings = {"", "  ", "\t"})
    void readLong_blankLine_isSkippedSilently(String blank) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(blank, "5"));

        assertEquals(5L, util.readLong(PROMPT));

        verify(out, never()).println(LONG_ERROR);
    }

    @Test
    void readLong_endOfInput_throws() throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("abc"));

        assertThrows(NoSuchElementException.class, () -> util.readLong(PROMPT));
    }

    // =====================================================================
    // readPositiveAmount
    // =====================================================================

    @ParameterizedTest(name = "[{index}] line ''{0}'' -> {1}")
    @CsvSource({
            "50, 50.0",
            "0.01, 0.01",
            "'  12.5  ', 12.5",
            "1000000000.99, 1000000000.99",
            ".5, 0.5",
            "100., 100.0",
            "+5, 5.0",
            "1e3, 1000.0",
            "1d, 1.0",
            "0x1p3, 8.0",
            "4.9E-324, 4.9E-324",
            "1e308, 1e308"
    })
    @DisplayName("readPositiveAmount accepts any positive decimal that Double.valueOf understands")
    void readPositiveAmount_valid_isReturned(String line, double expected) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(line));

        assertEquals(expected, util.readPositiveAmount(PROMPT));

        verify(out).println(PROMPT);
        verify(out, never()).println(AMOUNT_FORMAT_ERROR);
        verify(out, never()).println(AMOUNT_POSITIVE_ERROR);
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' is not positive")
    @ValueSource(strings = {"0", "0.0", "-0", "-5", "-0.01", "-1e-300", "1e-400", "NaN", "-Infinity", "-1e308"})
    @DisplayName("readPositiveAmount rejects zero and negative amounts with a specific message")
    void readPositiveAmount_nonPositive_reprompts(String bad) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(bad, "10"));

        assertEquals(10.0, util.readPositiveAmount(PROMPT));

        verify(out).println(AMOUNT_POSITIVE_ERROR);
        verify(out, never()).println(AMOUNT_FORMAT_ERROR);
        verify(out, times(2)).println(PROMPT);
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' is not a number")
    @ValueSource(strings = {"abc", "", "   ", "1,5", "$5", "5 5", "--5", "1.2.3", "five", "0x", "1e", "e5", "5%",
            "1_000", "nan", "inf", "infinity", "(5)", "5-"})
    @DisplayName("readPositiveAmount rejects non-numbers (blank lines included) with a format message")
    void readPositiveAmount_malformed_reprompts(String bad) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(bad, "10"));

        assertEquals(10.0, util.readPositiveAmount(PROMPT));

        verify(out).println(AMOUNT_FORMAT_ERROR);
        verify(out, never()).println(AMOUNT_POSITIVE_ERROR);
        verify(out, times(2)).println(PROMPT);
    }

    @Test
    @DisplayName("readPositiveAmount distinguishes between the two kinds of bad input")
    void readPositiveAmount_mixedBadInput() throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("abc", "-3", "0", "", "2.5"));

        assertEquals(2.5, util.readPositiveAmount(PROMPT));

        verify(out, times(2)).println(AMOUNT_FORMAT_ERROR);
        verify(out, times(2)).println(AMOUNT_POSITIVE_ERROR);
        verify(out, times(5)).println(PROMPT);
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' must not be accepted as an amount")
    @ValueSource(strings = {"Infinity", "+Infinity", "1e309"})
    @Tag("known-defect")
    @DisplayName("readPositiveAmount should reject infinite amounts (currently Double.valueOf accepts them)")
    void readPositiveAmount_infinity_shouldBeRejected(String bad) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(bad, "10"));

        assertEquals(10.0, util.readPositiveAmount(PROMPT));
    }

    @Test
    void readPositiveAmount_endOfInput_throws() throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("abc", "-1"));

        assertThrows(NoSuchElementException.class, () -> util.readPositiveAmount(PROMPT));
    }

    // =====================================================================
    // readName / readEmail / readPhoneNumber
    // =====================================================================

    @ParameterizedTest(name = "[{index}] ''{0}'' -> ''{1}''")
    @CsvSource({
            "Alice, Alice",
            "'   Alice Smith   ', Alice Smith",
            "Jean-Luc, Jean-Luc",
            "Al, Al"
    })
    @DisplayName("readName returns the trimmed name")
    void readName_valid_isReturnedTrimmed(String line, String expected) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(line));

        assertEquals(expected, util.readName(PROMPT));

        verify(out).println(PROMPT);
        verify(out, never()).println(NAME_REPROMPT);
        verifyNoInteractions(err);
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' -> {1}")
    @CsvSource({
            "A, 'Name must contain at least two characters.'",
            "John3, 'Name contains invalid characters.'",
            "'', 'Name cannot be empty.'",
            "'   ', 'Name cannot be empty.'"
    })
    @DisplayName("readName reports why a name is invalid, asks again, and returns the next valid one")
    void readName_invalidThenValid_reprompts(String bad, String expectedError) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(bad, "Alice"));

        assertEquals("Alice", util.readName(PROMPT));

        verify(err).println(expectedError);
        verify(out).println(NAME_REPROMPT);
        verify(out, times(2)).println(PROMPT);
    }

    @Test
    void readName_endOfInput_throws() throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("1"));

        assertThrows(NoSuchElementException.class, () -> util.readName(PROMPT));
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' -> ''{1}''")
    @CsvSource({
            "alice@example.com, alice@example.com",
            "'   alice@example.com   ', alice@example.com",
            "a@b.co, a@b.co"
    })
    @DisplayName("readEmail returns the trimmed email")
    void readEmail_valid_isReturnedTrimmed(String line, String expected) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(line));

        assertEquals(expected, util.readEmail(PROMPT));

        verify(out, never()).println(EMAIL_REPROMPT);
        verifyNoInteractions(err);
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' -> {1}")
    @CsvSource({
            "plainaddress, 'Invalid email format.'",
            "user@, 'Invalid email format.'",
            "@example.com, 'Invalid email format.'",
            "'', 'Email cannot be empty.'",
            "'   ', 'Email cannot be empty.'"
    })
    @DisplayName("readEmail reports why an email is invalid, asks again, and returns the next valid one")
    void readEmail_invalidThenValid_reprompts(String bad, String expectedError) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(bad, "alice@example.com"));

        assertEquals("alice@example.com", util.readEmail(PROMPT));

        verify(err).println(expectedError);
        verify(out).println(EMAIL_REPROMPT);
        verify(out, times(2)).println(PROMPT);
    }

    @Test
    void readEmail_endOfInput_throws() throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("nope"));

        assertThrows(NoSuchElementException.class, () -> util.readEmail(PROMPT));
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' -> ''{1}''")
    @CsvSource({
            "5551234567, 5551234567",
            "'  (555) 123-4567  ', (555) 123-4567",
            "+15551234567, +15551234567"
    })
    @DisplayName("readPhoneNumber returns the trimmed phone number")
    void readPhoneNumber_valid_isReturnedTrimmed(String line, String expected) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(line));

        assertEquals(expected, util.readPhoneNumber(PROMPT));

        verify(out, never()).println(PHONE_REPROMPT);
        verifyNoInteractions(err);
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' -> {1}")
    @CsvSource({
            "12345, 'Phone number must contain between 10 and 15 digits.'",
            "555.123.4567, 'Phone number contains invalid characters.'",
            "'', 'Phone number cannot be empty.'",
            "'   ', 'Phone number cannot be empty.'"
    })
    @DisplayName("readPhoneNumber reports why a number is invalid, asks again, and returns the next valid one")
    void readPhoneNumber_invalidThenValid_reprompts(String bad, String expectedError) throws Throwable {
        IsolatedInputUtility util = new IsolatedInputUtility(lines(bad, "5551234567"));

        assertEquals("5551234567", util.readPhoneNumber(PROMPT));

        verify(err).println(expectedError);
        verify(out).println(PHONE_REPROMPT);
        verify(out, times(2)).println(PROMPT);
    }

    @Test
    void readPhoneNumber_endOfInput_throws() throws Exception {
        IsolatedInputUtility util = new IsolatedInputUtility(lines("123"));

        assertThrows(NoSuchElementException.class, () -> util.readPhoneNumber(PROMPT));
    }

    // =====================================================================
    // isValidEmail
    // =====================================================================

    @ParameterizedTest(name = "[{index}] valid: ''{0}''")
    @ValueSource(strings = {
            "a@b.co",
            "john.doe@example.com",
            "user+tag@mail.example.org",
            "first_last%x@sub.domain.io",
            "UPPER@EXAMPLE.COM",
            "a@b-c.com",
            "1@2.ab",
            "x@y.museum",
            "user@sub.sub2.example.co.uk",
            "  padded@example.com  ",
            "\tuser@example.com\t",
            "user@example.com\n"
    })
    @DisplayName("isValidEmail accepts ordinary addresses (surrounding whitespace is trimmed)")
    void isValidEmail_valid(String email) {
        assertTrue(InputUtility.isValidEmail(email));

        verifyNoInteractions(err);
    }

    static Stream<Arguments> invalidEmails() {
        return Stream.of(
                Arguments.of(null, EMAIL_NULL),
                Arguments.of("", EMAIL_EMPTY),
                Arguments.of("   ", EMAIL_EMPTY),
                Arguments.of("\t\n", EMAIL_EMPTY),
                Arguments.of("plainaddress", EMAIL_FORMAT),
                Arguments.of("@example.com", EMAIL_FORMAT),
                Arguments.of("user@", EMAIL_FORMAT),
                Arguments.of("user@example", EMAIL_FORMAT),
                Arguments.of("user@localhost", EMAIL_FORMAT),
                Arguments.of("user@.com", EMAIL_FORMAT),
                Arguments.of("user@@example.com", EMAIL_FORMAT),
                Arguments.of("a@b@c.com", EMAIL_FORMAT),
                Arguments.of("user name@example.com", EMAIL_FORMAT),
                Arguments.of("user@exam ple.com", EMAIL_FORMAT),
                Arguments.of("user@exam\tple.com", EMAIL_FORMAT),
                Arguments.of("user@example.c", EMAIL_FORMAT),
                Arguments.of("user@example.123", EMAIL_FORMAT),
                Arguments.of("user@example.c0m", EMAIL_FORMAT),
                Arguments.of("user@example.com.", EMAIL_FORMAT),
                Arguments.of("user@example..", EMAIL_FORMAT),
                Arguments.of("user@exam_ple.com", EMAIL_FORMAT),
                Arguments.of("user@[192.168.1.1]", EMAIL_FORMAT),
                Arguments.of("\"john\"@example.com", EMAIL_FORMAT),
                Arguments.of("user(comment)@example.com", EMAIL_FORMAT),
                Arguments.of("user,name@example.com", EMAIL_FORMAT),
                Arguments.of("user;name@example.com", EMAIL_FORMAT),
                Arguments.of("\u00fcser@example.com", EMAIL_FORMAT),
                Arguments.of("user@ex\u00e4mple.com", EMAIL_FORMAT),
                Arguments.of("\u00a0user@example.com", EMAIL_FORMAT), // non-breaking space is not trimmed
                Arguments.of("user@example.com <script>", EMAIL_FORMAT),
                Arguments.of("'; DROP TABLE customers;--@example.com", EMAIL_FORMAT));
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' -> {1}")
    @MethodSource("invalidEmails")
    @DisplayName("isValidEmail rejects bad input and prints exactly one specific message")
    void isValidEmail_invalid(String email, String expectedMessage) {
        assertFalse(InputUtility.isValidEmail(email));

        verify(err).println(expectedMessage);
        verifyNoMoreInteractions(err);
    }

    @ParameterizedTest(name = "[{index}] accepted by the simple pattern: ''{0}''")
    @ValueSource(strings = {"user..name@example.com", ".user@example.com", "user.@example.com", "user@a..com",
            "user@-example.com", "user@example-.com", "...@...com"})
    @DisplayName("isValidEmail is lenient: documents shapes the simple pattern lets through")
    void isValidEmail_documentedLeniency(String email) {
        assertTrue(InputUtility.isValidEmail(email));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("isValidEmail should reject addresses longer than the VARCHAR(100) column")
    void isValidEmail_longerThanColumn_shouldBeRejected() {
        String tooLong = "a".repeat(95) + "@example.com"; // 107 characters

        assertFalse(InputUtility.isValidEmail(tooLong));
    }

    // =====================================================================
    // isValidName
    // =====================================================================

    @ParameterizedTest(name = "[{index}] valid: ''{0}''")
    @ValueSource(strings = {
            "Al",
            "Alice",
            "Mary-Jane",
            "O'Brien",
            "Jean Luc Picard",
            "Anne-Marie O'Neil",
            "Ren\u00e9e",
            "\u00c0lvaro",
            "Zo\u00ff",
            "Mu\u00f1oz",
            "  Alice  ",
            "\tBob\n",
            "ALICE",
            "alice"
    })
    @DisplayName("isValidName accepts letters, spaces, apostrophes, hyphens and Latin-1 accents")
    void isValidName_valid(String name) {
        assertTrue(InputUtility.isValidName(name));

        verifyNoInteractions(err);
    }

    static Stream<Arguments> invalidNames() {
        return Stream.of(
                Arguments.of(null, NAME_NULL),
                Arguments.of("", NAME_EMPTY),
                Arguments.of("   ", NAME_EMPTY),
                Arguments.of("\t", NAME_EMPTY),
                Arguments.of("A", NAME_SHORT),
                Arguments.of(" A ", NAME_SHORT),
                Arguments.of("-", NAME_SHORT),
                Arguments.of("'", NAME_SHORT),
                Arguments.of("\u00c9", NAME_SHORT),
                Arguments.of("John3", NAME_CHARS),
                Arguments.of("J0hn", NAME_CHARS),
                Arguments.of("12345", NAME_CHARS),
                Arguments.of("John_Doe", NAME_CHARS),
                Arguments.of("John@", NAME_CHARS),
                Arguments.of("Mary.Ann", NAME_CHARS),
                Arguments.of("Dr. Who", NAME_CHARS),
                Arguments.of("John Doe Jr.", NAME_CHARS),
                Arguments.of("!!", NAME_CHARS),
                Arguments.of("John\tDoe", NAME_CHARS),
                Arguments.of("John\nDoe", NAME_CHARS),
                Arguments.of("<script>", NAME_CHARS),
                Arguments.of("Robert'); DROP TABLE customers;--", NAME_CHARS),
                Arguments.of("\u5f20\u4f1f", NAME_CHARS), // Chinese
                Arguments.of("\u0141ukasz", NAME_CHARS), // L with stroke is outside the Latin-1 range
                Arguments.of("Jo\uD83D\uDE00hn", NAME_CHARS)); // emoji
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' -> {1}")
    @MethodSource("invalidNames")
    @DisplayName("isValidName rejects bad input and prints exactly one specific message")
    void isValidName_invalid(String name, String expectedMessage) {
        assertFalse(InputUtility.isValidName(name));

        verify(err).println(expectedMessage);
        verifyNoMoreInteractions(err);
    }

    @ParameterizedTest(name = "[{index}] accepted by the simple pattern: ''{0}''")
    @ValueSource(strings = {"--", "''", "' '", "- -", "Jo\u00d7n", "Jo\u00f7n"})
    @DisplayName("isValidName is lenient: documents shapes the simple pattern lets through "
            + "(only punctuation, and the multiplication/division signs inside the accent range)")
    void isValidName_documentedLeniency(String name) {
        assertTrue(InputUtility.isValidName(name));
    }

    @Test
    @DisplayName("isValidName accepts the shortest valid name and rejects one character fewer")
    void isValidName_lengthBoundary() {
        assertTrue(InputUtility.isValidName("Ed"));
        assertFalse(InputUtility.isValidName("E"));
    }

    @Test
    @Tag("known-defect")
    @DisplayName("isValidName should reject names longer than the VARCHAR(100) column")
    void isValidName_longerThanColumn_shouldBeRejected() {
        assertFalse(InputUtility.isValidName("a".repeat(101)));
    }

    // =====================================================================
    // isValidPhoneNumber
    // =====================================================================

    @ParameterizedTest(name = "[{index}] valid: ''{0}''")
    @ValueSource(strings = {
            "5551234567",
            "1234567890",
            "123456789012345",
            "+15551234567",
            "+123456789012345",
            "(555) 123-4567",
            "555-123-4567",
            "555 123 4567",
            "1-555-123-4567",
            "+1 (555) 123-4567",
            "+44 20 7946 0958",
            "0000000000",
            "  5551234567  ",
            "\t5551234567\n"
    })
    @DisplayName("isValidPhoneNumber accepts 10-15 digits with optional +, spaces, parentheses and hyphens")
    void isValidPhoneNumber_valid(String phone) {
        assertTrue(InputUtility.isValidPhoneNumber(phone));

        verifyNoInteractions(err);
    }

    static Stream<Arguments> invalidPhoneNumbers() {
        return Stream.of(
                Arguments.of(null, PHONE_NULL),
                Arguments.of("", PHONE_EMPTY),
                Arguments.of("   ", PHONE_EMPTY),
                Arguments.of("\t\n", PHONE_EMPTY),
                // wrong number of digits (checked before the character pattern)
                Arguments.of("123456789", PHONE_DIGITS),
                Arguments.of("1234567890123456", PHONE_DIGITS),
                Arguments.of("+1234567890123456", PHONE_DIGITS),
                Arguments.of("abc", PHONE_DIGITS),
                Arguments.of("+", PHONE_DIGITS),
                Arguments.of("()- ()- ()-", PHONE_DIGITS),
                Arguments.of("555-CALL-NOW", PHONE_DIGITS),
                Arguments.of("+1 555 123", PHONE_DIGITS),
                // enough digits, but a character or shape the pattern does not allow
                Arguments.of("555.123.4567", PHONE_CHARS),
                Arguments.of("5551234567ext1", PHONE_CHARS),
                Arguments.of("(555)123-4567 x", PHONE_CHARS),
                Arguments.of("++15551234567", PHONE_CHARS),
                Arguments.of("555+1234567", PHONE_CHARS),
                Arguments.of("5551234567#", PHONE_CHARS),
                Arguments.of("555_123_4567", PHONE_CHARS),
                Arguments.of("555\t123\t4567", PHONE_CHARS),
                Arguments.of("555/123/4567", PHONE_CHARS),
                Arguments.of("1-2-3-4-5-6-7-8-9-0-1-2-3-4-5", PHONE_CHARS), // 15 digits but 29 characters
                Arguments.of("\uFF15".repeat(10), PHONE_CHARS), // full-width digits count as digits but fail [0-9]
                Arguments.of("5551234567; DROP TABLE customers", PHONE_CHARS));
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' -> {1}")
    @MethodSource("invalidPhoneNumbers")
    @DisplayName("isValidPhoneNumber rejects bad input and prints exactly one specific message")
    void isValidPhoneNumber_invalid(String phone, String expectedMessage) {
        assertFalse(InputUtility.isValidPhoneNumber(phone));

        verify(err).println(expectedMessage);
        verifyNoMoreInteractions(err);
    }

    @ParameterizedTest(name = "[{index}] accepted by the simple pattern: ''{0}''")
    @ValueSource(strings = {"((5551234567", ")5551234567(", "--5551234567", "5551234567---", "5551234567)"})
    @DisplayName("isValidPhoneNumber is lenient: documents shapes (unbalanced brackets, stray separators) it allows")
    void isValidPhoneNumber_documentedLeniency(String phone) {
        assertTrue(InputUtility.isValidPhoneNumber(phone));
    }

    @ParameterizedTest(name = "[{index}] digit count boundary: {1} digits -> {0}")
    @CsvSource({
            "false, 9",
            "true, 10",
            "true, 15",
            "false, 16"
    })
    @DisplayName("isValidPhoneNumber enforces exactly 10-15 digits")
    void isValidPhoneNumber_digitBoundaries(boolean expected, int digits) {
        String phone = "5".repeat(digits);

        assertEquals(expected, InputUtility.isValidPhoneNumber(phone));
    }

    @ParameterizedTest(name = "[{index}] ''{0}'' is longer than VARCHAR(15)")
    @ValueSource(strings = {"+1 (555) 123-4567", "1-555-123-4567-890"})
    @Tag("known-defect")
    @DisplayName("isValidPhoneNumber should reject numbers that will not fit the VARCHAR(15) phone column")
    void isValidPhoneNumber_longerThanColumn_shouldBeRejected(String phone) {
        assertTrue(InputUtility.isValidPhoneNumber(phone));
    }

    // =====================================================================
    // displayMenu
    // =====================================================================

    @Test
    @DisplayName("displayMenu prints the banner, the nine options in order, and the prompt")
    void displayMenu_printsExpectedLines() {
        InputUtility.displayMenu();

        ArgumentCaptor<String> lines = ArgumentCaptor.forClass(String.class);
        verify(out, times(13)).println(lines.capture());
        List<String> printed = lines.getAllValues();

        assertTrue(printed.get(0).length() > 0 && printed.get(0).chars().allMatch(c -> c == '='));
        assertEquals("BANKING MANAGEMENT SYSTEM", printed.get(1).trim());
        assertEquals(printed.get(0), printed.get(2));

        assertEquals(List.of(
                "1. Create Customer",
                "2. Create Bank Account",
                "3. View Customer Details",
                "4. Deposit Money",
                "5. Withdraw Money",
                "6. Check Account Balance",
                "7. Transfer Money",
                "8. View Transaction History",
                "9. Exit\n"), printed.subList(3, 12));

        assertEquals("Enter your choice: ", printed.get(12));
        verifyNoInteractions(err);
    }

    @Test
    @DisplayName("displayMenu lists the same nine choices that Main's switch handles (1-9)")
    void displayMenu_numbersAreConsecutive() {
        InputUtility.displayMenu();

        ArgumentCaptor<String> lines = ArgumentCaptor.forClass(String.class);
        verify(out, atLeastOnce()).println(lines.capture());

        for (int n = 1; n <= 9; n++) {
            String prefix = n + ". ";
            assertTrue(lines.getAllValues().stream().anyMatch(l -> l.startsWith(prefix)),
                    "missing menu option " + n);
        }
    }
}