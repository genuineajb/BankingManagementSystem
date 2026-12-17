package com.banking.operations;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.banking.BankOperations;
import com.banking.database.DBConnection;
import com.banking.exception.DuplicateEmailException;
import com.banking.exception.InsufficientBalanceException;
import com.banking.exception.InvalidAccountException;
import com.banking.exception.InvalidAmountException;
import com.banking.exception.SameAccountInTransferException;
import com.banking.model.*;
import com.banking.utility.*;

public class BankingOperations implements BankOperations {
	
	private static final Logger logger =
            LoggerFactory.getLogger(BankingOperations.class);
	
	public BankingOperations() {
	}
	
	// -------- ROW MAPPERS --------
	// convert current row of a ResultSet into a model object. They read the row; the caller is responsible for calling result.next()
	
	private Customer mapCustomerRow(ResultSet result) throws SQLException {
		Customer customer = new Customer();
		customer.setCustomerId(result.getInt("customer_id"));
		customer.setCustomerEmail(result.getString("email"));
		customer.setCustomerName(result.getString("customer_name"));
		customer.setCustomerPhone(result.getString("phone"));
		logger.trace("Mapped customer row for customer {}", customer.getCustomerId());
		return customer;
	}
	
	private Account mapAccountRow(ResultSet result) throws SQLException {
		Account account = null;
		long accNum = result.getLong("account_number");
		double balance = result.getDouble("balance");
		int customerId = result.getInt("customer_id");
		String accountType = result.getString("account_type");
		LocalDate date = result.getDate("created_date").toLocalDate();
		
		if ("Savings".equals(accountType)) {
			account = new SavingsAccount(customerId, accNum, accountType);
		} else {
			account = new CurrentAccount(customerId, accNum, accountType);
		}
		account.setBalance(balance);
		account.setCreationDate(date);
		return account;
	}
	
	private Transaction mapTransactionRow(ResultSet result) throws SQLException {
		Transaction transaction = new Transaction();
		transaction.setTransactionId(result.getInt("transaction_id"));
		transaction.setAccountNumber(result.getLong("account_number"));
		transaction.setTransactionType(result.getString("transaction_type"));
		transaction.setAmount(result.getDouble("amount"));
		transaction.setEntryType(result.getString("entry_type"));
		transaction.setTransactionReference(result.getString("transaction_reference"));
		transaction.setTransactionDate(result.getTimestamp("transaction_date").toLocalDateTime());
		
		return transaction;
	}
	
	
	// -------- HELPER METHODS ---------
	
	private Customer getCustomerById(int id) throws SQLException {
		
		DBConnection db = new DBConnection();
		
		String sql = "SELECT * FROM customers WHERE customer_id = ?";
		Customer customer = null;
		
		try (
				Connection conn = db.getConnection();
				PreparedStatement stmt = conn.prepareStatement(sql);
		) {
			stmt.setInt(1, id);
			try (ResultSet result = stmt.executeQuery()) {
				if (result.next()) {
					customer = mapCustomerRow(result);
				}
			}	
		}
		
		return customer;
	}
	
	
	private Account getAccount(long accNum) throws SQLException {
		String sql = "SELECT * FROM accounts WHERE account_number = ?";
		DBConnection db = new DBConnection();
		Account act = null;
		
		try (
				Connection conn = db.getConnection();
				PreparedStatement stmt = conn.prepareStatement(sql);	
		){
			stmt.setLong(1, accNum);
			try (ResultSet result = stmt.executeQuery()) {
				if (result.next()) {
					act = mapAccountRow(result);
				}
			}
			
		} 
		return act;
	}
	
	
	
	
	
	private void updateBalance(double amount, long accNum, Connection conn) throws SQLException {
		String sql = "UPDATE accounts SET balance = balance + ? WHERE account_number = ?";
		
		try (PreparedStatement stmt = conn.prepareStatement(sql);) {
			stmt.setDouble(1, amount);
			stmt.setLong(2, accNum);
			
			int rowsAffected = stmt.executeUpdate();
			if (rowsAffected != 1) {
				// logger.error("Expected: 1 row affected, Actual: " + rowsAffected + " rows affected");
				throw new SQLException("Account " + accNum + " not updated");
			} 
		} 
	}
	
	
	private void insertTransaction(Transaction txn, Connection conn) throws SQLException {
		String sql = "INSERT INTO transactions (account_number, transaction_type, amount, entry_type, "
				+ "transaction_reference, transaction_date) VALUES (?, ?, ?, ?, ?, ?)";
		
		try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
			stmt.setLong(1, txn.getAccountNumber());
			stmt.setString(2, txn.getTransactionType());
			stmt.setDouble(3, txn.getAmount());
			stmt.setString(4, txn.getEntryType());
			stmt.setString(5, txn.getTransactionReference());
			stmt.setTimestamp(6, Timestamp.valueOf(txn.getTransactionDate()));
			
			int rowsAffected = stmt.executeUpdate();
			if (rowsAffected != 1) {
				// logger.error("Expected: 1 row affected, Actual: " + rowsAffected + " rows affected");
				throw new SQLException("Transaction insertion failure");
			} else {
				try (ResultSet generatedKeys = stmt.getGeneratedKeys()) {
					if (generatedKeys.next()) {
						txn.setTransactionId(generatedKeys.getInt(1));
					}
				}
			}
		} 
	}
	
	
	private List<Transaction> getTransactionHistoryList(long accNum) throws SQLException {
		DBConnection db = new DBConnection();
		
		String sql = "SELECT t.* FROM transactions AS t JOIN accounts AS a ON"
				+ " t.account_number = a.account_number WHERE t.account_number = ? "
				+ "ORDER BY t.transaction_date";
		
		List<Transaction> transactionHistory = null;
		
		try (
				Connection conn = db.getConnection();
				PreparedStatement stmt = conn.prepareStatement(sql);
		) {
			
			stmt.setLong(1, accNum);
			
			ResultSet result = stmt.executeQuery();
			transactionHistory = new ArrayList<>();
			
			while (result.next()) {
				Transaction transaction = mapTransactionRow(result);
				transactionHistory.add(transaction);
			}
		} 
		return transactionHistory;
	}
	
	
	
	// ---------- BANKING METHODS BELOW ----------
	
	public void createCustomer() throws DuplicateEmailException, SQLException {
		DBConnection db = new DBConnection();
		
		String name = InputUtility.readName("Enter a name: ");
		String email = InputUtility.readEmail("Enter an email: ");
		String phoneNumber = InputUtility.readPhoneNumber("Enter a phone number: ");
		
		Customer newCustomer = new Customer(name, email, phoneNumber);
		String sql = "INSERT INTO customers (customer_name, email, phone) VALUES (?, ?, ?)";
		
		try (
			Connection conn = db.getConnection();
			PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
		) {
			stmt.setString(1, newCustomer.getCustomerName());
			stmt.setString(2, newCustomer.getCustomerEmail());
			stmt.setString(3, newCustomer.getCustomerPhone());
			
			int rowsAffected = stmt.executeUpdate();
			if (rowsAffected != 1) {
				throw new SQLException("Failed to insert correct number of rows");
			} 
				
			try (ResultSet generatedKeys = stmt.getGeneratedKeys()) {
				if (generatedKeys.next()) {
					newCustomer.setCustomerId(generatedKeys.getInt(1));
				}
			}
			System.out.println("Customer " + newCustomer.getCustomerId() + " created.");
		} catch (SQLIntegrityConstraintViolationException e) {
			throw new DuplicateEmailException("That email is already registered within the system");
		}
	}
	
	
	public void createAccount() throws InvalidAccountException, SQLException {
		DBConnection db = new DBConnection();
		
		int id = InputUtility.readInt("Enter a customer ID: ");
		Customer customer = getCustomerById(id);
		if (customer == null) {
			// logger.error("CUSTOMER " + id + " DOESN'T EXIST");
			throw new InvalidAccountException("Customer was not found in the database");
		}
		
		String typePrompt = "Select Account Type (1: Savings, 2: Current)";
		int type = InputUtility.readIntWithinRange(typePrompt, 1, 2);
		long accNum = AccountNumberGenerator.generate();
		
		Account act = (type == 1) ? new SavingsAccount(id, accNum, "Savings") : new CurrentAccount(id, accNum, "Current");
		String sql = "INSERT INTO accounts (account_number, customer_id, account_type, balance, created_date) VALUES (?, ?, ?, ?, ?)";
		
		try (
				Connection conn = db.getConnection();
				PreparedStatement stmt = conn.prepareStatement(sql);
		) {
			stmt.setLong(1, act.getAccountNumber());
			stmt.setInt(2, act.getCustomerId());
			stmt.setString(3, act.getAccountType());
			stmt.setDouble(4, act.getBalance());
			stmt.setObject(5, LocalDate.now());
			
			int rowsAffected = stmt.executeUpdate();
			if (rowsAffected != 1) {
				throw new SQLException("Failed to insert account into database");
			}
			System.out.println("Account " + accNum + " created.");
		} 
	}
	
	
	public void viewCustomerDetails() throws InvalidAccountException, SQLException {		
		int id = InputUtility.readInt("Enter a customer ID: ");
		// logger.debug("Customer ID input: " + id);
		
		Customer customer = getCustomerById(id);
		
		if (customer == null) {
			//logger.error("Account with id " + id + " doesn't exist in the database");
			throw new InvalidAccountException("No account with this id exists");
		}
		
		System.out.println(customer);
		//logger.info("Customer details successfully displayed");
	}
	
	
	public void depositMoney() throws InvalidAccountException, InvalidAmountException, SQLException {
		DBConnection db = new DBConnection();
		
		long accNum = InputUtility.readLong("Enter an Account Number: ");
		Account act = getAccount(accNum);
		if (act == null) {
			//logger.error("NO ACCOUNT WITH ACCOUNT NUMBER " + accNum + " EXISTS");
			throw new InvalidAccountException("There's no account with this id");
		}
		
		double deposit = InputUtility.readPositiveAmount("How much do you want to deposit?");
		// logger.debug("Deposit Amount: " + depositAmount);
		
		String reference = "TXN-D-" + UUID.randomUUID().toString();
		Transaction txn = new Transaction(accNum, "DEPOSIT", deposit, "CREDIT", reference, LocalDateTime.now());
		
		try (Connection conn = db.getConnection()) {
			conn.setAutoCommit(false);
			try {
				updateBalance(deposit, accNum, conn);
				insertTransaction(txn, conn);
				conn.commit();
				System.out.println("Deposit of " + deposit + " to account " + accNum + " was successful!");
			} catch (SQLException e) {
				conn.rollback();
				throw e;
			}
			
		}
	}
	
	
	public void withdrawMoney() throws InvalidAccountException, InvalidAmountException, InsufficientBalanceException, SQLException {
		DBConnection db = new DBConnection();
		
		long accNum = InputUtility.readLong("Enter an Account Number: ");
		Account act = getAccount(accNum);
		if (act == null) {
			//logger.error();
			throw new InvalidAccountException("There's no account with this account number.");
		}
		
		double withdrawal = InputUtility.readPositiveAmount("How much would you like to withdraw");
		if (!act.canWithdraw(withdrawal)) {
			throw new InsufficientBalanceException("Withdrawing " + withdrawal + " would put the balance lower than the minimum: " + act.getMinimumBalance());
		}
		
		String reference = "TXN-W-" + UUID.randomUUID().toString();
		Transaction txn = new Transaction(accNum, "WITHDRAWAL", withdrawal, "DEBIT", reference, LocalDateTime.now());
		
		try (Connection conn = db.getConnection()) {
			conn.setAutoCommit(false);
			try {
				updateBalance(-withdrawal, accNum, conn);
				insertTransaction(txn, conn);
				conn.commit();
				System.out.println("Withdrawal of " + withdrawal + " from " + accNum + " was successful!");
			} catch (SQLException e) {
				conn.rollback();
				throw e;
			}
		}
	}
	
	
	public void checkBalance() throws InvalidAccountException, SQLException {
		long accNum = InputUtility.readLong("Enter your account number: ");
		Account act = getAccount(accNum);
		if (act == null) {
			throw new InvalidAccountException("An account with this account number doesn't exist.");
		}
		
		System.out.println("The balance for account " + accNum + " is: " + act.getBalance());
	}
	
	
	public void fundTransfer() throws InvalidAccountException, SameAccountInTransferException, InsufficientBalanceException, SQLException {
		DBConnection db = new DBConnection();
		
		long senderAccNum = InputUtility.readLong("Enter sender's account number: ");
		Account senderAcc = getAccount(senderAccNum);
		if (senderAcc == null) {
			logger.error("INVALID SENDER ACCOUNT NUMBER");
			throw new InvalidAccountException("Invalid account number for sender");
		}
		
		long receiverAccNum = InputUtility.readLong("Enter receiver's account number: ");
		Account receiverAcc = getAccount(receiverAccNum);
		if (receiverAcc == null) {
			logger.error("INVALID RECEIVER ACCOUNT NUMBER");
			throw new InvalidAccountException("Invalid account number for receiver");
		}
		
		if (senderAccNum == receiverAccNum) {
			logger.error("An account cannot transfer funds to itself.");
			throw new SameAccountInTransferException("A customer cannot transfer money to themself.");
		}
		
		double transferAmt = InputUtility.readPositiveAmount("Enter the amount to transfer: ");
		if (!senderAcc.canTransfer(transferAmt)) {
			logger.error("Sender has insufficient funds");
			throw new InsufficientBalanceException("Sender doesn't have enough funds to withdraw");
		}
		
		String reference = "TXN-TFR-" + UUID.randomUUID().toString();
		LocalDateTime now = LocalDateTime.now();
		double fee = senderAcc.calculateTransferFee(transferAmt);
		Transaction senderTxn = new Transaction(senderAccNum, "TRANSFER", transferAmt + fee, "DEBIT", reference, now);
		Transaction receiverTxn = new Transaction(receiverAccNum, "TRANSFER", transferAmt, "CREDIT", reference, now);
		
		try (Connection conn = db.getConnection()) {
			conn.setAutoCommit(false);
			try {
				updateBalance(transferAmt, receiverAccNum, conn);
				updateBalance(-(transferAmt + fee), senderAccNum, conn);
				insertTransaction(senderTxn, conn);
				insertTransaction(receiverTxn, conn);
				conn.commit();
				System.out.println("Transfer " + reference + " from " + senderAccNum + " to " + receiverAccNum + " was successful!");
			} catch (SQLException e) {
				conn.rollback();
				throw e;
			}
		}
	}
	
	
	public void transactionHistory() throws InvalidAccountException, SQLException {
		long accNum = InputUtility.readLong("Enter the account number whose transaction history you want to see: ");
		Account act = getAccount(accNum);
		if (act == null) {
			logger.error("INVALID ACCOUNT NUMBER, NO TRANSACTION HISTORY");
			throw new InvalidAccountException("There is no account that has account number: " + accNum);
		}
		
		List<Transaction> transactionHistory = getTransactionHistoryList(accNum);
		
		double amountDeposited = transactionHistory.stream()
				.filter(t -> t.getTransactionType().equals("DEPOSIT"))
				.mapToDouble(Transaction::getAmount)
				.sum();
		double amountWithdrawn = transactionHistory.stream()
				.filter(t -> t.getTransactionType().equals("WITHDRAWAL"))
				.mapToDouble(Transaction::getAmount)
				.sum();
		double amountTransferredOut = transactionHistory.stream()
				.filter(t -> t != null && t.getTransactionType().equals("TRANSFER")
						&& t.getEntryType().equals("DEBIT"))
				.mapToDouble(Transaction::getAmount)
				.sum();
		double amountTransferredIn = transactionHistory.stream()
				.filter(t -> t != null && t.getTransactionType().equals("TRANSFER")
						&& t.getEntryType().equals("CREDIT"))
				.mapToDouble(Transaction::getAmount)
				.sum();
		int transactionCount = transactionHistory.size();
		
		System.out.println("------ TRANSACTION SUMMARY ------");
		System.out.println(transactionCount + " transactions");
		System.out.println("Total amount deposited: " + amountDeposited);
		System.out.println("Total amount withdrawn: " + amountWithdrawn);
		System.out.println("Total amount transferred to other accounts: " + amountTransferredOut);
		System.out.println("Total amount transferred in from other accounts: " + amountTransferredIn);
		
		for (int i = 0; i < transactionHistory.size(); i++) {
			System.out.println(transactionHistory.get(i));
		}
	}
	
	
} // end of class