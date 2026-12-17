package com.banking;

import java.sql.SQLException;

import com.banking.exception.DuplicateEmailException;
import com.banking.exception.InsufficientBalanceException;
import com.banking.exception.InvalidAccountException;
import com.banking.exception.InvalidAmountException;
import com.banking.exception.SameAccountInTransferException;


public interface BankOperations {
	
	void createCustomer() throws DuplicateEmailException, SQLException;
	
	void createAccount() throws SQLException;
	
	void viewCustomerDetails() throws InvalidAccountException, SQLException;
	
	void depositMoney() throws InvalidAccountException, InvalidAmountException, SQLException;
	
	void withdrawMoney() throws InvalidAccountException, InvalidAmountException, InsufficientBalanceException, SQLException;
	
	void checkBalance() throws InvalidAccountException, SQLException;
	
	void fundTransfer() throws InvalidAccountException, SameAccountInTransferException, InsufficientBalanceException, SQLException;
	
	void transactionHistory() throws InvalidAccountException, SQLException;
}
