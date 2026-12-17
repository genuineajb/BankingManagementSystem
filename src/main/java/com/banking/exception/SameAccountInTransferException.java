package com.banking.exception;

public class SameAccountInTransferException extends RuntimeException {

	/**
	 * 
	 */
	private static final long serialVersionUID = 1L;

	
	public SameAccountInTransferException(String message) {
		super(message);
	}
}
