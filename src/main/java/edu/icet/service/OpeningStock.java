package edu.icet.service;

import edu.icet.model.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

final class OpeningStock {
    private OpeningStock() {}

    static PharmacyData create(LocalDate today) {
        var suppliers = List.of(
                new Contact(1, "Northline Pharma", "020 5550 0101", "orders@northline.example", "14 Market Road"),
                new Contact(2, "Harbour Medical Supply", "020 5550 0102", "sales@harbour.example", "52 Station Road"),
                new Contact(3, "Green Cross Wholesale", "020 5550 0103", "dispatch@greencross.example", "8 Lake View Road"));
        var customers = List.of(
                new Contact(1, "Ananya Rao", "020 5550 0121", "ananya@example.com", ""),
                new Contact(2, "Kabir Mehta", "020 5550 0122", "", ""),
                new Contact(3, "Meera Shah", "020 5550 0123", "", ""));
        var stock = List.of(
                batch(1, "Paracetamol 500 mg", "Pain relief", "PC-241", today.plusDays(240), 84, 20, "28.00", 1),
                batch(2, "Cetirizine 10 mg", "Allergy", "CT-108", today.plusDays(19), 7, 12, "42.00", 1),
                batch(3, "ORS Orange", "Hydration", "OR-319", today.plusDays(170), 62, 16, "24.00", 2),
                batch(4, "Vitamin C 500 mg", "Supplements", "VC-072", today.plusDays(220), 32, 12, "119.00", 3),
                batch(5, "Saline Nasal Spray", "Cold care", "SN-413", today.plusDays(14), 14, 8, "95.00", 2),
                batch(6, "Antiseptic Solution", "First aid", "AS-155", today.plusDays(220), 24, 8, "78.00", 3),
                batch(7, "Adhesive Bandages", "First aid", "AB-603", today.plusDays(440), 9, 15, "55.00", 2),
                batch(8, "Calcium + Vitamin D", "Supplements", "CD-027", today.plusDays(280), 28, 10, "145.00", 3),
                batch(9, "Antacid Tablets", "Digestive care", "AT-112", today.minusDays(3), 4, 8, "49.00", 1),
                batch(10, "Digital Thermometer", "Equipment", "DT-201", today.plusDays(740), 16, 5, "189.00", 2));
        var history = List.of(
                sale(1, today.minusDays(6), stock.get(0), 5, "Walk-in"),
                sale(2, today.minusDays(5), stock.get(3), 2, "Ananya Rao"),
                sale(3, today.minusDays(4), stock.get(5), 2, "Walk-in"),
                sale(4, today.minusDays(3), stock.get(7), 2, "Meera Shah"),
                sale(5, today.minusDays(2), stock.get(2), 4, "Walk-in"),
                sale(6, today.minusDays(1), stock.get(9), 2, "Kabir Mehta"),
                sale(7, today, stock.get(3), 2, "Ananya Rao"),
                sale(8, today, stock.get(0), 3, "Walk-in"));
        return new PharmacyData(stock, suppliers, customers, history, 11, 4, 4, 9);
    }

    private static StockBatch batch(int id, String name, String category, String batch,
                                    LocalDate expiry, int units, int reorder, String price, int supplier) {
        return new StockBatch(id, name, category, batch, expiry, units, reorder, new BigDecimal(price), supplier);
    }

    private static Transaction sale(int id, LocalDate date, StockBatch batch, int units, String customer) {
        var line = new Transaction.Line(batch.id(), batch.name(), batch.batch(), units, batch.price());
        return new Transaction(id, Transaction.Kind.SALE, date.atTime(9, 15 + id), customer,
                "Cash", "Opening records", List.of(line), line.total(), BigDecimal.ZERO.setScale(2));
    }
}
