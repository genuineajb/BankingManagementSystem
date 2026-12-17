package com.banking.utility;

import java.util.UUID;

public class AccountNumberGenerator {
	
	public static long generate() {
		long positiveBits = (UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE);
		long generatedLong = 1_000_000_000L + (positiveBits % 9_000_000_000L);
		return generatedLong;
	}
	
	public static int generateInt() {
	    long msb = UUID.randomUUID().getMostSignificantBits();
	    int positiveBits = Long.hashCode(msb) & Integer.MAX_VALUE;
	    int generatedInt = 100_000_000 + (positiveBits % 900_000_000);
	    return generatedInt;
	}
	
}
