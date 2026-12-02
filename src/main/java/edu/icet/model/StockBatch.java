package edu.icet.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDate;

public record StockBatch(int id, String name, String category, String batch,
                         LocalDate expiry, int quantity, int reorderLevel,
                         BigDecimal price, int supplierId) implements Serializable {
    public boolean expired(LocalDate today) {
        return expiry.isBefore(today);
    }

    public boolean expiring(LocalDate today) {
        return !expired(today) && !expiry.isAfter(today.plusDays(30));
    }

    public boolean low() {
        return quantity <= reorderLevel;
    }

    public StockBatch withQuantity(int newQuantity) {
        return new StockBatch(id, name, category, batch, expiry, newQuantity, reorderLevel, price, supplierId);
    }
}
