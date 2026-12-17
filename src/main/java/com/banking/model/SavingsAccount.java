package com.banking.model;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.banking.Main;

public class SavingsAccount extends Account {
	
	private static final Logger logger =
            LoggerFactory.getLogger(Main.class);
	
	private static final double MIN_BALANCE = 100;
	
	public SavingsAccount(int id, long accNum, String accountType) {
		super(id, accNum, accountType);
	}
	
	// Might delete later if not needed
	public SavingsAccount() {
		setAccountType("Savings");
	}
	
	
	@Override
	public double getMinimumBalance() {
		logger.debug("SavingsAccount getMinimumBalance for Account # " + getAccountNumber());
		return MIN_BALANCE;
	}

}
