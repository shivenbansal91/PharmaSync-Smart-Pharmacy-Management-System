package edu.icet.model;

import java.io.Serializable;
import java.util.List;

public record PharmacyData(List<StockBatch> stock, List<Contact> suppliers,
                           List<Contact> customers, List<Transaction> transactions,
                           int nextStock, int nextSupplier, int nextCustomer, int nextTransaction)
        implements Serializable {
    public PharmacyData {
        stock = List.copyOf(stock);
        suppliers = List.copyOf(suppliers);
        customers = List.copyOf(customers);
        transactions = List.copyOf(transactions);
    }
}
