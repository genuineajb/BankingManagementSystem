package com.banking.model;

import java.time.LocalDateTime;


public class Transaction {
	
	private int transactionId;
	private long accountNumber;
	private String transactionType;
	private double amount;
	private String entryType;
	private String transactionReference;
	private LocalDateTime transactionDate;
	
	public Transaction() {
	}
	
	public Transaction(long account, String txnType, double amount, String entryType, String reference, LocalDateTime date) {
		this.accountNumber = account;
		this.transactionType = txnType;
		this.amount = amount;
		this.entryType = entryType;
		this.transactionReference = reference;
		this.transactionDate = date;
	}

	public int getTransactionId() {
		return transactionId;
	}

	public void setTransactionId(int transactionId) {
		this.transactionId = transactionId;
	}

	public long getAccountNumber() {
		return accountNumber;
	}

	public void setAccountNumber(long accountNumber) {
		this.accountNumber = accountNumber;
	}

	public String getTransactionType() {
		return transactionType;
	}

	public void setTransactionType(String transactionType) {
		this.transactionType = transactionType;
	}

	public double getAmount() {
		return amount;
	}

	public void setAmount(double amount) {
		this.amount = amount;
	}
	
	public String getEntryType() {
		return entryType;
	}
	
	public void setEntryType(String entryType) {
		this.entryType = entryType;
	}

	public String getTransactionReference() {
		return transactionReference;
	}

	public void setTransactionReference(String transactionReference) {
		this.transactionReference = transactionReference;
	}

	public LocalDateTime getTransactionDate() {
		return transactionDate;
	}

	public void setTransactionDate(LocalDateTime transactionDate) {
		this.transactionDate = transactionDate;
	}
	
	
	@Override
	public String toString() {
		return "Transaction " + transactionId + ": [Account Number: " + accountNumber
				+ ", Type: " + transactionType + ", Amount: " + amount + ", Date: " + transactionDate
				+ ", Entry Type: " + entryType +", Transaction Reference: " + transactionReference + "]";
	}
	
}

