package tests;

import org.junit.platform.suite.api.SelectClasses;
import org.junit.platform.suite.api.Suite;
import org.junit.platform.suite.api.SuiteDisplayName;



@Suite
@SuiteDisplayName("MyTestSuite")
@SelectClasses({
    AccountTest.class,
    //CustomerTest.class,
    //TransactionTest.class,
    InputUtilityTest.class,
    BankingOperationsTest.class
})

public class MyTestSuite {
}
