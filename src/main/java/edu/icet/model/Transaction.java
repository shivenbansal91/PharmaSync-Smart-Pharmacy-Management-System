package edu.icet.model;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record Transaction(int id, Kind kind, LocalDateTime time, String contact,
                          String payment, String operator, List<Line> lines,
                          BigDecimal subtotal, BigDecimal discount) implements Serializable {
    public enum Kind { SALE, DELIVERY }

    public Transaction {
        lines = List.copyOf(lines);
    }

    public BigDecimal total() {
        return subtotal.subtract(discount);
    }

    public String reference() {
        return "%s-%04d".formatted(kind == Kind.SALE ? "S" : "R", id);
    }

    public record Line(int batchId, String name, String batch, int quantity, BigDecimal unitPrice)
            implements Serializable {
        public BigDecimal total() {
            return unitPrice.multiply(BigDecimal.valueOf(quantity));
        }
    }
}
