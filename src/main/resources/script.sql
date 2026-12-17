CREATE DATABASE IF NOT EXISTS banking_db;

USE banking_db;

DROP TABLE IF EXISTS transactions;
DROP TABLE IF EXISTS accounts;
DROP TABLE IF EXISTS customers;

CREATE TABLE customers (
	customer_id INT AUTO_INCREMENT PRIMARY KEY,
    customer_name VARCHAR(100),
    email VARCHAR(100) UNIQUE,
    phone VARCHAR(15)
);

CREATE TABLE accounts (
	account_number BIGINT PRIMARY KEY,
    customer_id INT,
    account_type VARCHAR(20),
    balance DECIMAL(12, 2),
    created_date DATE DEFAULT (CURRENT_DATE),
    FOREIGN KEY (customer_id) REFERENCES customers(customer_id) ON DELETE CASCADE, 
    CHECK (account_type IN ('Savings', 'Current')),
    CONSTRAINT chk_bal1 CHECK(balance >= 0)
);

CREATE TABLE transactions (
	transaction_id INT AUTO_INCREMENT PRIMARY KEY,
    account_number BIGINT,
    transaction_type VARCHAR(20),
    amount DECIMAL(12,2),
    entry_type VARCHAR(10),
    transaction_reference VARCHAR(50),
    transaction_date TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CHECK (transaction_type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')),
    CHECK (entry_type IN ("DEBIT", "CREDIT"))
);

INSERT INTO customers (customer_name, email, phone)
VALUES 
	("bill", "b@email.com", "1111111111"),
	("jim", "j@email.com", "2222222222"),
	("rachel", "r@email.com", "3333333333");

INSERT INTO accounts (account_number, customer_id, account_type, balance, created_date)
VALUES
    (1000000001, 1, 'Savings', 1500.00, '2026-10-01'),
    (1000000002, 2, 'Current', 750.00, '2026-10-05'),
    (1000000003, 3, 'Savings', 300.00, '2026-10-12');

INSERT INTO transactions (account_number, transaction_type, amount, entry_type, transaction_reference, transaction_date)
VALUES
    (1000000001, 'DEPOSIT', 500.00, 'CREDIT', 'TXN-D-1001', '2026-10-02 10:15:00'),
    (1000000002, 'WITHDRAWAL', 100.00, 'DEBIT', 'TXN-W-1002', '2026-10-06 14:30:00'),
    (1000000001, 'TRANSFER', 250.00, 'DEBIT', 'TXN-T-1003', '2026-10-15 09:45:00');
