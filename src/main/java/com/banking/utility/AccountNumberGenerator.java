package com.banking.utility;

import java.util.UUID;

public class AccountNumberGenerator {
	
	public static long generate() {
		long positiveBits = (UUID.randomUUID().getMostSignificantBits() & Long.MAX_VALUE);
		long generatedLong = 1_000_000_000L + (positiveBits % 9_000_000_000L);
		return generatedLong;
	}
}
