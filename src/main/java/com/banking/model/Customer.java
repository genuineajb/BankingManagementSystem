package com.banking.model;

public class Customer {
	
	private String customerName;
	private String customerEmail;
	private String customerPhone;
	private int customerId;
	
	
	public Customer() {
	}
	
	public Customer(String name, String email, String phoneNumber) {
		this.customerName = name;
		this.customerEmail = email;
		this.customerPhone = phoneNumber;
		
	}

	public String getCustomerName() {
		return customerName;
	}

	public void setCustomerName(String customerName) {
		this.customerName = customerName;
	}

	public String getCustomerEmail() {
		return customerEmail;
	}

	public void setCustomerEmail(String customerEmail) {
		this.customerEmail = customerEmail;
	}

	public String getCustomerPhone() {
		return customerPhone;
	}

	public void setCustomerPhone(String customerPhone) {
		this.customerPhone = customerPhone;
	}

	public int getCustomerId() {
		return customerId;
	}

	public void setCustomerId(int customerId) {
		this.customerId = customerId;
	}

	@Override
	public String toString() {
		return "Customer " + customerId + " [Name: " + customerName + ", Email: " + customerEmail + ", Phone: " + customerPhone + "]";
	}
	
	
	
}
