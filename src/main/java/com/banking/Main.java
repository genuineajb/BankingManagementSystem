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
		
		Scanner sc = InputUtility.scanner;
		BankOperations bank = new BankingOperations();
		
		boolean running = true;
		logger.info("Banking Management System Starting Up");
		while (running) {
			InputUtility.displayMenu();
			logger.trace("Bank Menu displayed");
			String choice = sc.nextLine();
			
			switch (choice) {
			case "1":
				try {
					bank.createCustomer();
				} catch (DuplicateEmailException e1) {
					System.out.println(e1.getMessage());
				} catch (SQLException e) {
					System.out.println(e.getMessage());
					logger.error("createCustomer failed");
				}
				logger.info("Customer created successfully");
				break;
			case "2":
				try {
					bank.createAccount();
					logger.info("Account created successfully");
				} catch (InvalidAccountException e) {
					System.out.println(e.getMessage());
					logger.error("INVALID ACCOUNT INFO DURING CREATION");
				} catch (SQLException e2) {
					System.out.println(e2.getMessage());
					logger.error("SQL ERROR: PROBLEM WITH DATABASE");
				}
				break;
			case "3":
				try {
					bank.viewCustomerDetails();
					logger.info("Customer details acquired successfully");
				} catch (InvalidAccountException e) {
					System.out.println(e.getMessage());
					logger.error("INVALID ACCOUNT INFO DURING ATTEMPT TO RETRIEVE CUSTOMER DETAILS");
				} catch (SQLException e2) {
					System.out.println(e2.getMessage());
					logger.error("SQL ERROR; PROBLEM WITH DATABASE");
				}
				break;
			case "4":
				try {
					bank.depositMoney();
					logger.info("Successful deposit");
				} catch (InvalidAmountException e) {
					System.out.println(e.getMessage());
					logger.error("INVALID AMOUNT DURING DEPOSIT ATTEMPT");
				} catch (InvalidAccountException e2) {
					System.out.println(e2.getMessage());
					logger.error("INVALID ACCOUNT INFO DURING ATTEMPT TO DEPOSIT FUNDS");
				} catch (SQLException e3) {
					System.out.println(e3.getMessage());
					logger.error("SQL ERROR: PROBLEM WITH DATABASE");
				}
				break;
			case "5":
				try {
					bank.withdrawMoney();
					logger.info("Successful withdrawal");
				} catch (InvalidAmountException e) {
					System.out.println(e.getMessage());
					logger.error("INVALID AMOUNT DURING WITHDRAWAL ATTEMPT");
				} catch (InsufficientBalanceException e2) {
					System.out.println(e2.getMessage());
					logger.error("INSUFFICENT BALANCE FOR WITHDRAWAL");
				} catch (InvalidAccountException e3) {
					System.out.println(e3.getMessage());
					logger.error("INVALID ACCOUNT INFO DURING ATTEMPT TO WITHDRAW FUNDS");
				} catch (SQLException e4) {
					System.out.println(e4.getMessage());
					logger.error("SQL ERROR; PROBLEM WITH DATABASE");
				}
				break;
			case "6":
				try {
					bank.checkBalance();
					logger.info("Successful check balance operation");
				} catch (InvalidAccountException e) {
					System.out.println(e.getMessage());
					logger.error("INVALID ACCOUNT INFO DURING ATTEMPT TO CHECK ACCOUNT BALANCE");
				} catch (SQLException e2) {
					System.out.println(e2.getMessage());
				}
				break;
			case "7":
				try {
					bank.fundTransfer();
					logger.info("Successful fund transfer");
				} catch (SameAccountInTransferException e) {
					System.out.println(e.getMessage());
					logger.error("UNSUCCESSFUL TRANSFER: ACCOUNT TRIED TO TRANSFER TO ITSELF");
				} catch (InvalidAccountException e2) {
					System.out.println(e2.getMessage());
					logger.error("INVALID ACCOUNT INFO DURING ATTEMPT TO TRANSFER MONEY");
				} catch (InsufficientBalanceException e3) {
					System.out.println(e3.getMessage());
					logger.error("INSUFFICIENT BALANCE TO FUND THE TRANSFER");
				} catch (SQLException e4) {
					System.out.println(e4.getMessage());
					logger.error("SQL DATABASE ERROR");
				}
				break;
			case "8":
				try {
					bank.transactionHistory();
					logger.info("Successful display of transaction history");
				} catch (InvalidAccountException e) {
					System.out.println(e.getMessage());
					logger.error("INVALID ACCOUNT INFO DURING ATTEMPT TO DISPLAY TRANSACTION HISTORY");
				} catch (SQLException e2) {
					System.out.println(e2.getMessage());
					logger.error("SQL ERROR DURING TRANSACTION_HISTORY");
				}
				break;
			case "9":
				running = false;
				logger.info("Exiting program");
				break;
			default:
				System.out.println("That's not an option. Please choose a number 1-9.");
				logger.warn("Invalid Bank Display Menu Choice");
				break;
			}
			
		}
		sc.close();
	}

}
