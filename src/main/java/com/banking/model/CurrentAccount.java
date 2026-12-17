package com.banking.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.banking.Main;

public class CurrentAccount extends Account{
	private static final Logger logger =
            LoggerFactory.getLogger(Main.class);
	
	private static final double TRANSFER_FEE_RATE = 0.02;
	private static final double FEE_THRESHOLD = 200;
	
	public CurrentAccount(int id, long accNum, String accountType) {
		super(id, accNum, accountType);
	}
	
	// Might delete later if not needed
	public CurrentAccount() {
		setAccountType("Current");
	}

	@Override
	public double calculateTransferFee(double amount) {
		logger.debug("CurrentAccount calculateTransferFee for Account # " + getAccountNumber());
		// apply a 2% transfer fee on transfers that are at least $200
		if (amount < FEE_THRESHOLD) {
			return 0;
		}
		double fee = BigDecimal.valueOf(amount)
				.multiply(BigDecimal.valueOf(TRANSFER_FEE_RATE))
				.setScale(2, RoundingMode.HALF_EVEN)
				.doubleValue();
		return fee;
		
	}
	
	
}
