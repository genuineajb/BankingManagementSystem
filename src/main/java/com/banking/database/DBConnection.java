package com.banking.database;

import java.io.FileReader;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;


public class DBConnection {
	
	private static final Properties properties = new Properties();
	
	static {
		try (FileReader fr = new FileReader("src/main/resources/db.properties")) {
			properties.load(fr);
		} catch (IOException e) {
			System.err.println("Couldn't load db.properties");
			e.printStackTrace();
		};
	}
	
	
	public Connection getConnection() {
		
		String dbURL = properties.getProperty("dbURL");
		String dbUsername = properties.getProperty("dbUsername");
		String dbPasswd = properties.getProperty("dbPasswd");
		
		try {
			Connection conn = DriverManager.getConnection(dbURL, dbUsername, dbPasswd);
			
			if (conn != null) {
				return conn;
			} else {
				System.out.println("Incorrect credentials");
			}
			
		} catch (SQLException e) {
			e.printStackTrace();
		}
		
		return null;
	}
}
	