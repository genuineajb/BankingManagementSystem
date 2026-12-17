package com.banking;

import com.banking.exception.DuplicateEmailException;
import com.banking.exception.InsufficientBalanceException;
import com.banking.exception.InvalidAccountException;
import com.banking.exception.InvalidAmountException;
import com.banking.exception.SameAccountInTransferException;
import com.banking.operations.BankingOperations;
import com.banking.utility.InputUtility;

import java.sql.SQLException;
import java.util.Scanner;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class Main {
	
	private static final Logger logger =
            LoggerFactory.getLogger(Main.class);

	public static void main(String[] args) {
		
		// Shared Scanner so menu input and prompts inside the operations use the same stream.
		Scanner sc = InputUtility.scanner;
		BankOperations bank = new BankingOperations();
		
		boolean running = true;
		logger.info("Banking Management System Starting Up");
		
		// Main loop: show menu -> read choice -> run action -> repeat until option 9.
		while (running) {
			InputUtility.displayMenu();
			logger.trace("Bank Menu displayed");
			String choice = sc.nextLine();
			logger.debug("Menu choice entered: '{}'", choice);
			
			switch (choice) {
			case "1": // Create customer
				try {
					bank.createCustomer();
					logger.debug("createCustomer completed");
				} catch (DuplicateEmailException e1) {
					// Expected user error: the email is already registered.
					System.out.println(e1.getMessage());
					logger.warn("createCustomer rejected: {}", e1.getMessage());
				} catch (SQLException e) {
					System.out.println(e.getMessage());
					logger.error("createCustomer failed due to a database error", e);
				}
				break;
			case "2": // create account
				try {
					bank.createAccount();
					logger.debug("createAccount completed");
				} catch (InvalidAccountException e) {
					System.out.println(e.getMessage());
					logger.warn("createAccount rejected: {}", e.getMessage());
				} catch (SQLException e2) {
					System.out.println(e2.getMessage());
					logger.error("createAccount failed due to a database error", e2);
				}
				break;
			case "3": // view customer details
				try {
					bank.viewCustomerDetails();
					logger.debug("viewCustomerDetails completed");
				} catch (InvalidAccountException e) {
					System.out.println(e.getMessage());
					logger.warn("viewCustomerDetails rejected: {}", e.getMessage());
				} catch (SQLException e2) {
					System.out.println(e2.getMessage());
					logger.error("viewCustomerDetails failed due to a database error", e2);
				}
				break;
			case "4": // deposit money
				try {
					bank.depositMoney();
					logger.debug("depositMoney completed");
				} catch (InvalidAmountException e) {
					// Amount was zero, negative, or otherwise not allowed.
					System.out.println(e.getMessage());
					logger.warn("depositMoney rejected (invalid amount): {}", e.getMessage());
				} catch (InvalidAccountException e2) {
					System.out.println(e2.getMessage());
					logger.warn("depositMoney rejected (invalid account): {}", e2.getMessage());
				} catch (SQLException e3) {
					// The operations class rolls back before rethrowing, so no partial deposit remains.
					System.out.println(e3.getMessage());
					logger.error("depositMoney failed due to a database error", e3);
				}
				break;
			case "5": // withdraw money
				try {
					bank.withdrawMoney();
					logger.debug("withdrawMoney completed");
				} catch (InvalidAmountException e) {
					System.out.println(e.getMessage());
					logger.warn("withdrawMoney rejected (invalid amount): {}", e.getMessage());
				} catch (InsufficientBalanceException e2) {
					System.out.println(e2.getMessage());
					logger.warn("withdrawMoney rejected (insufficient balance): {}", e2.getMessage());
				} catch (InvalidAccountException e3) {
					System.out.println(e3.getMessage());
					logger.warn("withdrawMoney rejected (invalid account): {}", e3.getMessage());
				} catch (SQLException e4) {
					System.out.println(e4.getMessage());
					logger.error("withdrawMoney failed due to a database error", e4);
				}
				break;
			case "6": // check balance
				try {
					bank.checkBalance();
					logger.debug("checkBalance completed");
				} catch (InvalidAccountException e) {
					System.out.println(e.getMessage());
					logger.warn("checkBalance rejected: {}", e.getMessage());
				} catch (SQLException e2) {
					System.out.println(e2.getMessage());
					logger.error("checkBalance failed due to a database error", e2);
				}
				break;
			case "7": // Fund transfer
				try {
					bank.fundTransfer();
					logger.debug("fundTransfer completed");
				} catch (SameAccountInTransferException e) {
					System.out.println(e.getMessage());
					logger.warn("fundTransfer rejected (same account): {}", e.getMessage());
				} catch (InvalidAccountException e2) {
					// Either the sender or the receiver account does not exist.
					System.out.println(e2.getMessage());
					logger.warn("fundTransfer rejected (invalid account): {}", e2.getMessage());
				} catch (InsufficientBalanceException e3) {
					System.out.println(e3.getMessage());
					logger.warn("fundTransfer rejected (insufficient balance): {}", e3.getMessage());
				} catch (SQLException e4) {
					System.out.println(e4.getMessage());
					logger.error("fundTransfer failed due to a database error", e4);
				}
				break;
			case "8": // Transaction History
				try {
					bank.transactionHistory();
					logger.debug("transactionHistory completed");
				} catch (InvalidAccountException e) {
					System.out.println(e.getMessage());
					logger.warn("transactionHistory rejected: {}", e.getMessage());
				} catch (SQLException e2) {
					System.out.println(e2.getMessage());
					logger.error("transactionHistory failed due to a database error", e2);
				}
				break;
			case "9": // Exit: ends the while loop after this iteration
				running = false;
				logger.info("Exit requested, shutting down");
				break;
			default:
				// Anything other than "1"-"9" (including blank input) lands here.
				System.out.println("That's not an option. Please choose a number 1-9.");
				logger.warn("Invalid menu choice entered: '{}'", choice);
				break;
			}
			
		}
		sc.close();
	}

}
