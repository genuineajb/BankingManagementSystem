package com.banking.model;

import java.time.LocalDate;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.banking.Main;

public class Account {
	
	private static final Logger logger =
            LoggerFactory.getLogger(Main.class);
	
	private int customerId;
	private long accountNumber;
	private double balance;
	private String accountType;
	private LocalDate creationDate;
	
	public Account() {
	}
	
	public Account(int id, long accNum, String accountType) {
		this.customerId = id;
		this.accountNumber = accNum;
		this.accountType = accountType;
		this.balance = 0.0;
		
	}

	public int getCustomerId() {
		return customerId;
	}

	public void setCustomerId(int customerId) {
		this.customerId = customerId;
	}

	public long getAccountNumber() {
		return accountNumber;
	}

	public void setAccountNumber(long accountNumber) {
		this.accountNumber = accountNumber;
	}

	public double getBalance() {
		return balance;
	}

	public void setBalance(double balance) {
		this.balance = balance;
	}
	
	public String getAccountType() {
		return accountType;
	}

	public void setAccountType(String accountType) {
		this.accountType = accountType;
	}

	public LocalDate getCreationDate() {
		return creationDate;
	}

	public void setCreationDate(LocalDate creationDate) {
		this.creationDate = creationDate;
	}
	
	public double getMinimumBalance() {
		logger.debug("CurrentAccount getMinimumBalance for Account # " + getAccountNumber());
		return 0;
	}
	
	public boolean canWithdraw(double amount) {
		logger.debug("Minimum Balance: " + getMinimumBalance() + " Current Balance: " + getBalance() + ". Withdrawal Amount: " + amount);
		return getBalance() - amount >= getMinimumBalance();
	}
	
	public double calculateTransferFee(double amount) {
		logger.debug("Savings Account calculateTransferFee on Account # " + getAccountNumber());
		return 0;
	}
	
	public boolean canTransfer(double amount) {
		return getBalance() - amount - calculateTransferFee(amount) >= getMinimumBalance();
	}

	@Override
	public String toString() {
		return "Account " + accountNumber + ": [customerId=" + customerId + ", balance=" + balance
				+ ", account type=" + accountType + ", account created on: " + creationDate + "]";
	}
	
}
