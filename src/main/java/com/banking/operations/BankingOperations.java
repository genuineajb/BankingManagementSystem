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
		
		// The stored type decides which subclass (and therefore which withdrawal/transfer
		// rules and fees) applies. Any value other than "Savings" is treated as Current
		if ("Savings".equals(accountType)) {
			account = new SavingsAccount(customerId, accNum, accountType);
		} else {
			account = new CurrentAccount(customerId, accNum, accountType);
		}
		account.setBalance(balance);
		account.setCreationDate(date);
		logger.trace("Mapped account row: account={}, type={}", accNum, accountType);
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
		
		logger.trace("Mapped transaction row: id={}, ref={}",
				transaction.getTransactionId(), transaction.getTransactionReference());
		return transaction;
	}
	
	
	// -------- HELPER METHODS ---------
	// Each read helper opens its own short-lived connection. Writes that must succeed
	// or fail together (deposit, withdrawal, transfer) use a single shared connection instead.
	
	/** Returns the customer with this ID, or null if none exists. */
	private Customer getCustomerById(int id) throws SQLException {
		
		DBConnection db = new DBConnection();
		
		String sql = "SELECT * FROM customers WHERE customer_id = ?";
		Customer customer = null;
		
		logger.trace("getCustomerById({})", id);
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
		
		logger.debug("Customer lookup for id {}: {}", id, customer != null ? "found" : "not found");
		return customer;
	}
	
	
	/** Returns the account with this number, or null if none exists. */
	private Account getAccount(long accNum) throws SQLException {
		String sql = "SELECT * FROM accounts WHERE account_number = ?";
		DBConnection db = new DBConnection();
		Account act = null;
		
		logger.trace("getAccount({})", accNum);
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
		logger.debug("Account lookup for {}: {}", accNum, act != null ? "found" : "not found");
		return act;
	}
	
	
	/**
	 * Adds {@code amount} to the account balance (use a negative amount to subtract).
	 * Runs on the caller's connection so it joins the caller's transaction;
	 * this method never commits or rolls back by itself.
	 */
	private void updateBalance(double amount, long accNum, Connection conn) throws SQLException {
		String sql = "UPDATE accounts SET balance = balance + ? WHERE account_number = ?";
		
		logger.trace("updateBalance: account={}, delta={}", accNum, amount);
		try (PreparedStatement stmt = conn.prepareStatement(sql);) {
			stmt.setDouble(1, amount);
			stmt.setLong(2, accNum);
			
			int rowsAffected = stmt.executeUpdate();
			// Exactly one row must change. Anything else means the account vanished or
			// the key is not unique; throwing makes the caller roll back the whole transaction.
			if (rowsAffected != 1) {
				logger.error("Balance update for account {} affected {} rows (expected 1)", accNum, rowsAffected);
				throw new SQLException("Account " + accNum + " not updated");
			} 
		} 
	}
	
	/**
	 * Inserts one transaction row on the caller's connection (no commit here) and
	 * copies the database-generated ID back onto {@code txn}.
	 */
	private void insertTransaction(Transaction txn, Connection conn) throws SQLException {
		String sql = "INSERT INTO transactions (account_number, transaction_type, amount, entry_type, "
				+ "transaction_reference, transaction_date) VALUES (?, ?, ?, ?, ?, ?)";
		
		logger.trace("insertTransaction: account={}, type={}, entry={}, ref={}",
				txn.getAccountNumber(), txn.getTransactionType(), txn.getEntryType(), txn.getTransactionReference());
		try (PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
			stmt.setLong(1, txn.getAccountNumber());
			stmt.setString(2, txn.getTransactionType());
			stmt.setDouble(3, txn.getAmount());
			stmt.setString(4, txn.getEntryType());
			stmt.setString(5, txn.getTransactionReference());
			stmt.setTimestamp(6, Timestamp.valueOf(txn.getTransactionDate()));
			
			int rowsAffected = stmt.executeUpdate();
			if (rowsAffected != 1) {
				logger.error("Transaction insert for account {} affected {} rows (expected 1)",
						txn.getAccountNumber(), rowsAffected);
				throw new SQLException("Transaction insertion failure");
			} else {
				try (ResultSet generatedKeys = stmt.getGeneratedKeys()) {
					if (generatedKeys.next()) {
						txn.setTransactionId(generatedKeys.getInt(1));
						logger.debug("Inserted transaction id {} (ref {})",
								txn.getTransactionId(), txn.getTransactionReference());
					}
				}
			}
		} 
	}
	
	/** Returns all transactions for the account, oldest first. Never returns null on success. */
	private List<Transaction> getTransactionHistoryList(long accNum) throws SQLException {
		DBConnection db = new DBConnection();
		
		String sql = "SELECT t.* FROM transactions AS t JOIN accounts AS a ON"
				+ " t.account_number = a.account_number WHERE t.account_number = ? "
				+ "ORDER BY t.transaction_date";
		
		List<Transaction> transactionHistory = null;
		logger.trace("getTransactionHistoryList({})", accNum);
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
		logger.debug("Loaded {} transactions for account {}", transactionHistory.size(), accNum);
		return transactionHistory;
	}
	
	
	
	// ---------- BANKING METHODS BELOW ----------
	// Each method below is one menu action: it prompts the employee, validates,
	// talks to the database, and prints the result.
	
	/** Menu option 1: prompts for details and registers a new customer. */
	public void createCustomer() throws DuplicateEmailException, SQLException {
		DBConnection db = new DBConnection();
		logger.trace("createCustomer: start");
		
		String name = InputUtility.readName("Enter a name: ");
		String email = InputUtility.readEmail("Enter an email: ");
		String phoneNumber = InputUtility.readPhoneNumber("Enter a phone number: ");
		
		int customerId = AccountNumberGenerator.generateInt();
		
		Customer newCustomer = new Customer(name, email, phoneNumber);
		String sql = "INSERT INTO customers (customer_name, email, phone, customer_id) VALUES (?, ?, ?, ?)";
		
		try (
			Connection conn = db.getConnection();
			PreparedStatement stmt = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
		) {
			stmt.setString(1, newCustomer.getCustomerName());
			stmt.setString(2, newCustomer.getCustomerEmail());
			stmt.setString(3, newCustomer.getCustomerPhone());
			stmt.setInt(4, customerId);
			
			int rowsAffected = stmt.executeUpdate();
			if (rowsAffected != 1) {
				logger.error("Customer insert affected {} rows (expected 1)", rowsAffected);
				throw new SQLException("Failed to insert correct number of rows");
			} 
				
			// The database assigns customer_id (auto-increment); read it back for the confirmation.
			try (ResultSet generatedKeys = stmt.getGeneratedKeys()) {
				if (generatedKeys.next()) {
					newCustomer.setCustomerId(generatedKeys.getInt(1));
				}
			}
			logger.info("Customer {} created", newCustomer.getCustomerId());
			System.out.println("Customer " + newCustomer.getCustomerId() + " created.");
		} catch (SQLIntegrityConstraintViolationException e) {
			// The email column has a UNIQUE constraint, so this is how a duplicate surfaces.
			logger.warn("Customer creation rejected: email already registered");
			throw new DuplicateEmailException("That email is already registered within the system");
		}
	}
	
	
	/** Menu option 2: opens a Savings or Current account for an existing customer. */
	public void createAccount() throws InvalidAccountException, SQLException {
		DBConnection db = new DBConnection();
		logger.trace("createAccount: start");
		
		int id = InputUtility.readInt("Enter a customer ID: ");
		Customer customer = getCustomerById(id);
		if (customer == null) {
			logger.warn("Account creation rejected: customer {} does not exist", id);
			throw new InvalidAccountException("Customer was not found in the database");
		}
		
		String typePrompt = "Select Account Type (1: Savings, 2: Current)";
		int type = InputUtility.readIntWithinRange(typePrompt, 1, 2);
		long accNum = AccountNumberGenerator.generate();
		logger.debug("Creating account {} of type {} for customer {}", accNum, type == 1 ? "Savings" : "Current", id);
		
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
				logger.error("Account insert for customer {} affected {} rows (expected 1)", id, rowsAffected);
				throw new SQLException("Failed to insert account into database");
			}
			logger.info("Account {} ({}) created for customer {}", accNum, act.getAccountType(), id);
			System.out.println("Account " + accNum + " created.");
		} 
	}
	
	
	/** Menu option 3: prints the details of one customer. Read-only. */
	public void viewCustomerDetails() throws InvalidAccountException, SQLException {		
		int id = InputUtility.readInt("Enter a customer ID: ");
		logger.debug("Viewing details for customer {}", id);
		
		Customer customer = getCustomerById(id);
		
		if (customer == null) {
			logger.warn("Customer lookup failed: no customer with id {}", id);
			throw new InvalidAccountException("No account with this id exists");
		}
		
		System.out.println(customer);
		logger.info("Displayed details for customer {}", id);
	}
	
	
	/** Menu option 4: adds money to an account and records a CREDIT transaction. */
	public void depositMoney() throws InvalidAccountException, InvalidAmountException, SQLException {
		DBConnection db = new DBConnection();
		
		long accNum = InputUtility.readLong("Enter an Account Number: ");
		Account act = getAccount(accNum);
		if (act == null) {
			logger.warn("Deposit rejected: account {} does not exist", accNum);
			throw new InvalidAccountException("There's no account with this id");
		}
		
		// readPositiveAmount rejects zero/negative values (InvalidAmountException).
		double deposit = InputUtility.readPositiveAmount("How much do you want to deposit? ");
		logger.debug("Deposit requested: account={}, amount={}", accNum, deposit);
		
		// Reference format: TXN-D-<random UUID>. Prefix D = deposit.
		String reference = "TXN-D-" + UUID.randomUUID().toString();
		Transaction txn = new Transaction(accNum, "DEPOSIT", deposit, "CREDIT", reference, LocalDateTime.now());
		
		try (Connection conn = db.getConnection()) {
			// Manual transaction: the balance update and the ledger row must both
			// succeed or both be undone, otherwise balance and history would disagree.
			conn.setAutoCommit(false);
			try {
				updateBalance(deposit, accNum, conn);
				insertTransaction(txn, conn);
				conn.commit();
				logger.info("Deposit committed: ref={}, account={}, amount={}", reference, accNum, deposit);
				System.out.println("Deposit of " + deposit + " to account " + accNum + " was successful!");
			} catch (SQLException e) {
				logger.error("Deposit failed for account {}, rolling back (ref {})", accNum, reference, e);
				conn.rollback();
				throw e;
			}
			
		}
	}
	
	
	/** Menu option 5: removes money from an account and records a DEBIT transaction. */
	public void withdrawMoney() throws InvalidAccountException, InvalidAmountException, InsufficientBalanceException, SQLException {
		DBConnection db = new DBConnection();
		
		long accNum = InputUtility.readLong("Enter an Account Number: ");
		Account act = getAccount(accNum);
		if (act == null) {
			logger.warn("Withdrawal rejected: account {} does not exist", accNum);
			throw new InvalidAccountException("There's no account with this account number.");
		}
		
		double withdrawal = InputUtility.readPositiveAmount("How much would you like to withdraw? ");
		logger.debug("Withdrawal requested: account={}, amount={}, currentBalance={}",
				accNum, withdrawal, act.getBalance());
		
		// canWithdraw is polymorphic: Savings and Current accounts apply their own
		// minimum-balance rules.
		if (!act.canWithdraw(withdrawal)) {
			logger.warn("Withdrawal rejected: account {} would fall below minimum balance {} (amount {})",
					accNum, act.getMinimumBalance(), withdrawal);
			throw new InsufficientBalanceException("Withdrawing " + withdrawal + " would put the balance lower than the minimum: " + act.getMinimumBalance());
		}
		
		String reference = "TXN-W-" + UUID.randomUUID().toString();
		Transaction txn = new Transaction(accNum, "WITHDRAWAL", withdrawal, "DEBIT", reference, LocalDateTime.now());
		
		try (Connection conn = db.getConnection()) {
			conn.setAutoCommit(false);
			try {
				// Negative delta because updateBalance always adds.
				updateBalance(-withdrawal, accNum, conn);
				insertTransaction(txn, conn);
				conn.commit();
				logger.info("Withdrawal committed: ref={}, account={}, amount={}", reference, accNum, withdrawal);
				System.out.println("Withdrawal of " + withdrawal + " from " + accNum + " was successful!");
			} catch (SQLException e) {
				logger.error("Withdrawal failed for account {}, rolling back (ref {})", accNum, reference, e);
				conn.rollback();
				throw e;
			}
		}
	}
	
	/** Menu option 6: prints the current balance. Read-only. */
	public void checkBalance() throws InvalidAccountException, SQLException {
		long accNum = InputUtility.readLong("Enter your account number: ");
		Account act = getAccount(accNum);
		if (act == null) {
			logger.warn("Balance enquiry rejected: account {} does not exist", accNum);
			throw new InvalidAccountException("An account with this account number doesn't exist.");
		}
		logger.info("Balance enquiry served for account {}", accNum);
		System.out.println("The balance for account " + accNum + " is: " + act.getBalance());
	}
	
	
	/**
	 * Menu option 7: moves money between two accounts.
	 * Produces two ledger rows (sender DEBIT, receiver CREDIT) that share one reference.
	 */
	public void fundTransfer() throws InvalidAccountException, SameAccountInTransferException, InsufficientBalanceException, SQLException {
		DBConnection db = new DBConnection();
		
		long senderAccNum = InputUtility.readLong("Enter sender's account number: ");
		Account senderAcc = getAccount(senderAccNum);
		if (senderAcc == null) {
			logger.warn("Transfer rejected: sender account {} does not exist", senderAccNum);
			throw new InvalidAccountException("Invalid account number for sender");
		}
		
		long receiverAccNum = InputUtility.readLong("Enter receiver's account number: ");
		Account receiverAcc = getAccount(receiverAccNum);
		if (receiverAcc == null) {
			logger.warn("Transfer rejected: receiver account {} does not exist", receiverAccNum);
			throw new InvalidAccountException("Invalid account number for receiver");
		}
		
		if (senderAccNum == receiverAccNum) {
			logger.warn("Transfer rejected: account {} cannot transfer to itself", senderAccNum);
			throw new SameAccountInTransferException("A customer cannot transfer money to themself.");
		}
		
		double transferAmt = InputUtility.readPositiveAmount("Enter the amount to transfer: ");
		logger.debug("Transfer requested: sender={}, receiver={}, amount={}",
				senderAccNum, receiverAccNum, transferAmt);
		
		// Funds check uses the balance read above, BEFORE the transaction starts.
		if (!senderAcc.canTransfer(transferAmt)) {
			logger.warn("Transfer rejected: sender {} has insufficient funds for amount {}",
					senderAccNum, transferAmt);
			throw new InsufficientBalanceException("Sender doesn't have enough funds to withdraw");
		}
		
		// Both ledger rows share one reference (TXN-TFR-<UUID>) and one timestamp so the
		// two sides of the transfer can be matched later.
		String reference = "TXN-TFR-" + UUID.randomUUID().toString();
		LocalDateTime now = LocalDateTime.now();
		
		// The fee depends on the sender's account type. It is charged to the sender only:
		// the sender's debit is amount + fee, the receiver's credit is the amount alone.
		double fee = senderAcc.calculateTransferFee(transferAmt);
		logger.debug("Transfer {}: fee={}, senderDebit={}", reference, fee, transferAmt + fee);
		
		Transaction senderTxn = new Transaction(senderAccNum, "TRANSFER", transferAmt + fee, "DEBIT", reference, now);
		Transaction receiverTxn = new Transaction(receiverAccNum, "TRANSFER", transferAmt, "CREDIT", reference, now);
		
		try (Connection conn = db.getConnection()) {
			// One connection and one transaction cover all four writes, so the transfer is
			// atomic: a failure at any step undoes the earlier ones.
			conn.setAutoCommit(false);
			try {
				updateBalance(transferAmt, receiverAccNum, conn);
				updateBalance(-(transferAmt + fee), senderAccNum, conn);
				insertTransaction(senderTxn, conn);
				insertTransaction(receiverTxn, conn);
				conn.commit();
				logger.info("Transfer committed: ref={}, from={}, to={}, amount={}, fee={}",
						reference, senderAccNum, receiverAccNum, transferAmt, fee);
				System.out.println("Transfer " + reference + " from " + senderAccNum + " to " + receiverAccNum + " was successful!");
			} catch (SQLException e) {
				logger.error("Transfer {} failed (from={}, to={}), rolling back all changes",
						reference, senderAccNum, receiverAccNum, e);
				conn.rollback();
				throw e;
			}
		}
	}
	
	
	/** Menu option 8: prints a summary of totals followed by every transaction. Read-only. */
	public void transactionHistory() throws InvalidAccountException, SQLException {
		long accNum = InputUtility.readLong("Enter the account number whose transaction history you want to see: ");
		Account act = getAccount(accNum);
		if (act == null) {
			logger.warn("Transaction history rejected: account {} does not exist", accNum);
			throw new InvalidAccountException("There is no account that has account number: " + accNum);
		}
		
		List<Transaction> transactionHistory = getTransactionHistoryList(accNum);
		
		// Summary totals computed with streams. Each pass filters one kind of transaction
		// and sums its amounts. Transfers are split by entry type: DEBIT = money sent out,
		// CREDIT = money received. Note the sender's DEBIT amount includes the fee.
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
		logger.debug("History summary for account {}: count={}, deposited={}, withdrawn={}, out={}, in={}",
				accNum, transactionCount, amountDeposited, amountWithdrawn,
				amountTransferredOut, amountTransferredIn);
		
		System.out.println("------ TRANSACTION SUMMARY ------");
		System.out.println(transactionCount + " transactions");
		System.out.println("Total amount deposited: " + amountDeposited);
		System.out.println("Total amount withdrawn: " + amountWithdrawn);
		System.out.println("Total amount transferred to other accounts: " + amountTransferredOut);
		System.out.println("Total amount transferred in from other accounts: " + amountTransferredIn);
		
		for (int i = 0; i < transactionHistory.size(); i++) {
			System.out.println(transactionHistory.get(i));
		}
		logger.info("Displayed {} transactions for account {}", transactionCount, accNum);
	}
	
	
} // end of class