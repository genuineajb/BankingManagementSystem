package com.banking.utility;

import java.util.Scanner;
import java.util.regex.Pattern;

public class InputUtility {
	
	public static final Scanner scanner = new Scanner(System.in);
	
	public static void closeScanner() {
		scanner.close();
	}
	
	// Validates common email formats while keeping the rule simple and readable.
    private static final Pattern EMAIL_PATTERN = Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
	
    // Allows letters, spaces, apostrophes, and hyphens in names.
    private static final Pattern NAME_PATTERN = Pattern.compile("^[A-Za-zÀ-ÿ' -]+$");
    
    // Accepts 10 to 15 digits and optional +, spaces, parentheses, or hyphens.
    private static final Pattern PHONE_PATTERN = Pattern.compile("^\\+?[0-9 ()-]{10,20}$");
    
    
    public static int readInt(String prompt) {
    	while (true) {
    		System.out.println(prompt);
    		String line = scanner.nextLine().trim();
    		if (line != null && !line.isBlank()) {
    			try {
        			return Integer.parseInt(line);
        		} catch (NumberFormatException e) {
        			System.out.println("Please enter a valid whole number");
        		}
    		} else if (line == null) {
    			System.err.println("Input was null. Please enter a valid whole number.");
    		} else {
    			System.err.println("Input cannot be blank or have just spaces");
    		}
    	}
    }
    
    
    public static int readIntWithinRange(String prompt, int min, int max) {
    	while (true) {
    		int value = readInt(prompt);
    		if (value >= min && value <= max) {
    			return value;
    		}
    		System.out.println("Please enter a number between " + min + " and " + max);
    	}
    }
    
    
    public static long readLong(String prompt) {
    	while (true) {
    		System.out.println(prompt);
    		String line = scanner.nextLine().trim();
    		if (line != null && !line.isBlank()) {
    			try {
        			return Long.parseLong(line);
        		} catch (NumberFormatException e) {
        			System.out.println("Please enter a valid number");
        		}
    		} else if (line == null) {
    			System.err.println("Input cannot be null. Please enter a valid number");
    		} else {
    			System.err.println("Input cannot be blank or have just spaces");
    		}
    	}
    }
    
    
    public static double readPositiveAmount(String input) {
    	while (true) {
    		System.out.println(input);
    		String line = scanner.nextLine().trim();
    		try {
    			double amount = Double.valueOf(line);
    			if (amount > 0 && amount <= Double.MAX_VALUE) {
    				return amount;
    			}
    			System.out.println("Amount must be greater than 0 and less than infinity");
    		} catch (NumberFormatException | NullPointerException e) {
    			System.out.println("Please enter a valid decimal amount");
    		} 
    	}
    }
    
    
    public static String readName(String input) {
    	while (true) {
    		System.out.println(input);
    		String name = scanner.nextLine().trim();
    		if (isValidName(name)) {
    			return name;
    		}
    		System.out.println("Please enter a valid name: ");
    	}
    }
    
    
    public static String readEmail(String input) {
    	while (true) {
    		System.out.println(input);
    		String email = scanner.nextLine().trim();
    		if (isValidEmail(email)) {
    			return email;
    		}
    		System.out.println("Please enter a valid email: ");
    	}
    }
    
    
    public static String readPhoneNumber(String input) {
    	while (true) {
    		System.out.println(input);
    		String phone = scanner.nextLine().trim();
    		if (isValidPhoneNumber(phone)) {
    			return phone;
    		}
    		System.out.println("Please enter a valid phone number: ");
    	}
    }
    

    public static boolean isValidEmail(String email) {
    	// Reject null values before applying the regular expression.
    	if (email == null) {
    		System.err.println("Email cannot be null.");
    		return false;
    	}

    	// Trim removes accidental leading and trailing spaces.
    	String trimmedEmail = email.trim();

    	if (trimmedEmail.isEmpty()) {
    		System.err.println("Email cannot be empty.");
    		return false;
    	}
    	
    	if (trimmedEmail.length() > 100) {
    		System.err.println("Email must be 100 characters or less");
    		return false;
    	}

    	if (!EMAIL_PATTERN.matcher(trimmedEmail).matches()) {
    		System.err.println("Invalid email format.");
    		return false;
    	}

    	return true;
    }
    

    public static boolean isValidName(String name) {
        // Reject null values before processing the name.
        if (name == null) {
            System.err.println("Name cannot be null.");
            return false;
        }

        // Trim removes surrounding spaces.
        String trimmedName = name.trim();

        if (trimmedName.isEmpty()) {
            System.err.println("Name cannot be empty.");
            return false;
        }

        if (trimmedName.length() < 2) {
            System.err.println("Name must contain at least two characters.");
            return false;
        }
        
        if (trimmedName.length() > 100) {
        	System.err.println("Name must be 100 characters or less.");
        	return false;
        }

        if (!NAME_PATTERN.matcher(trimmedName).matches()) {
            System.err.println("Name contains invalid characters.");
            return false;
        }

        return true;
    }

    public static boolean isValidPhoneNumber(String phoneNumber) {
        // Reject null values before processing the phone number.
        if (phoneNumber == null) {
            System.err.println("Phone number cannot be null.");
            return false;
        }

        // Trim removes accidental leading and trailing spaces.
        String trimmedPhone = phoneNumber.trim();

        if (trimmedPhone.isEmpty()) {
            System.err.println("Phone number cannot be empty.");
            return false;
        }
        
        // Count only digits so formatting characters do not affect the length.
        long digitCount = trimmedPhone.chars()
                .filter(Character::isDigit)
                .count();

        if (digitCount < 10 || digitCount > 15) {
            System.err.println("Phone number must contain between 10 and 15 digits.");
            return false;
        }

        if (!PHONE_PATTERN.matcher(trimmedPhone).matches()) {
            System.err.println("Phone number contains invalid characters.");
            return false;
        }

        return true;
    }
    
	
	public static void displayMenu() {
		System.out.println("===================================");
		System.out.println("        BANKING MANAGEMENT SYSTEM");
		System.out.println("===================================");
		
		System.out.println("1. Create Customer");
		System.out.println("2. Create Bank Account");
		System.out.println("3. View Customer Details");
		System.out.println("4. Deposit Money");
		System.out.println("5. Withdraw Money");
		System.out.println("6. Check Account Balance");
		System.out.println("7. Transfer Money");
		System.out.println("8. View Transaction History");
		System.out.println("9. Exit\n");
		
		System.out.println("Enter your choice: ");
	}
}


