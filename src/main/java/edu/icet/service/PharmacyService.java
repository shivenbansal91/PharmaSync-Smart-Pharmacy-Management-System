package edu.icet.service;

import edu.icet.model.*;
import edu.icet.model.Transaction.Kind;
import edu.icet.repository.LocalStore;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;

public final class PharmacyService {
    public enum Directory { SUPPLIERS, CUSTOMERS }

    public record OrderLine(int batchId, int quantity, BigDecimal cost) {}

    private final LocalStore store;
    private final Clock clock;
    private PharmacyData data;

    public PharmacyService(LocalStore store, Clock clock) throws IOException {
        this.store = store;
        this.clock = clock;
        data = store.load();
        if (data == null) {
            data = OpeningStock.create(today());
            store.save(data);
        }
    }

    public PharmacyData data() {
        return data;
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    public List<Contact> contacts(Directory directory) {
        return directory == Directory.SUPPLIERS ? data.suppliers() : data.customers();
    }

    public void saveContact(Directory directory, Contact draft) {
        String name = required(draft.name(), "Name", 80);
        String phone = optional(draft.phone(), "Phone", 30);
        String email = optional(draft.email(), "Email", 100);
        String address = optional(draft.address(), "Address", 180);
        if (!email.isEmpty() && !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")) {
            throw new IllegalArgumentException("Enter a valid email address.");
        }
        var contacts = new ArrayList<>(contacts(directory));
        boolean supplier = directory == Directory.SUPPLIERS;
        int id = draft.id() == 0 ? (supplier ? data.nextSupplier() : data.nextCustomer()) : draft.id();
        var contact = new Contact(id, name, phone, email, address);
        if (draft.id() == 0) {
            contacts.add(contact);
        } else {
            contacts.set(indexOfContact(contacts, id), contact);
        }
        saveContacts(directory, contacts, draft.id() == 0);
    }

    public void removeContact(Directory directory, int id) {
        if (directory == Directory.SUPPLIERS && data.stock().stream().anyMatch(batch -> batch.supplierId() == id)) {
            throw new IllegalArgumentException("Assign a different supplier to its stock batches before removing it.");
        }
        var contacts = new ArrayList<>(contacts(directory));
        contacts.remove(indexOfContact(contacts, id));
        saveContacts(directory, contacts, false);
    }

    public void saveBatch(StockBatch draft) {
        String name = required(draft.name(), "Medicine name", 80);
        String category = required(draft.category(), "Category", 40);
        String batch = required(draft.batch(), "Batch number", 30);
        if (draft.expiry() == null) {
            throw new IllegalArgumentException("Select an expiry date.");
        }
        if (draft.quantity() < 0 || draft.reorderLevel() < 0) {
            throw new IllegalArgumentException("Stock and reorder level cannot be negative.");
        }
        indexOfContact(data.suppliers(), draft.supplierId());
        BigDecimal price = money(draft.price(), "Retail price");
        if (price.signum() == 0) {
            throw new IllegalArgumentException("Retail price must be greater than zero.");
        }
        if (data.stock().stream().anyMatch(row -> row.id() != draft.id()
                && row.name().equalsIgnoreCase(name) && row.batch().equalsIgnoreCase(batch))) {
            throw new IllegalArgumentException("That medicine and batch number already exist.");
        }
        var stock = new ArrayList<>(data.stock());
        boolean newBatch = draft.id() == 0;
        int id = newBatch ? data.nextStock() : draft.id();
        var item = new StockBatch(id, name, category, batch, draft.expiry(),
                draft.quantity(), draft.reorderLevel(), price, draft.supplierId());
        if (newBatch) {
            stock.add(item);
        } else {
            stock.set(indexOfBatch(stock, id), item);
        }
        persist(new PharmacyData(stock, data.suppliers(), data.customers(), data.transactions(),
                data.nextStock() + (newBatch ? 1 : 0), data.nextSupplier(), data.nextCustomer(), data.nextTransaction()));
    }

    public void removeBatch(int id) {
        var stock = new ArrayList<>(data.stock());
        stock.remove(indexOfBatch(stock, id));
        persist(new PharmacyData(stock, data.suppliers(), data.customers(), data.transactions(),
                data.nextStock(), data.nextSupplier(), data.nextCustomer(), data.nextTransaction()));
    }

    public Transaction checkout(List<OrderLine> order, int customerId, String payment,
                                BigDecimal discount, String operator) {
        String customer = customerId == 0 ? "Walk-in" : contactName(data.customers(), customerId);
        if (!List.of("Cash", "Card", "UPI").contains(payment)) {
            throw new IllegalArgumentException("Choose a payment method.");
        }
        return record(Kind.SALE, order, customer, payment, operator, 0, money(discount, "Discount"));
    }

    public Transaction receive(List<OrderLine> order, int supplierId, String operator) {
        return record(Kind.DELIVERY, order, contactName(data.suppliers(), supplierId),
                "", operator, supplierId, BigDecimal.ZERO.setScale(2));
    }

    private Transaction record(Kind kind, List<OrderLine> order, String contact, String payment,
                               String operator, int supplierId, BigDecimal discount) {
        if (order.isEmpty()) {
            throw new IllegalArgumentException("Add at least one item.");
        }
        var stock = new ArrayList<>(data.stock());
        var lines = new ArrayList<Transaction.Line>();
        var seen = new HashSet<Integer>();
        var subtotal = BigDecimal.ZERO.setScale(2);
        for (OrderLine line : order) {
            if (line.quantity() <= 0 || !seen.add(line.batchId())) {
                throw new IllegalArgumentException("Each batch needs one line with a positive quantity.");
            }
            int index = indexOfBatch(stock, line.batchId());
            StockBatch batch = stock.get(index);
            if (batch.expired(today())) {
                throw new IllegalArgumentException(batch.name() + " is past its expiry date.");
            }
            BigDecimal unitPrice;
            int newQuantity;
            if (kind == Kind.SALE) {
                if (line.quantity() > batch.quantity()) {
                    throw new IllegalArgumentException("Only " + batch.quantity() + " units of " + batch.name() + " are available.");
                }
                unitPrice = batch.price();
                newQuantity = batch.quantity() - line.quantity();
            } else {
                if (batch.supplierId() != supplierId) {
                    throw new IllegalArgumentException(batch.name() + " belongs to a different supplier.");
                }
                if (line.quantity() > Integer.MAX_VALUE - batch.quantity()) {
                    throw new IllegalArgumentException("That delivery would exceed the stock limit.");
                }
                unitPrice = money(line.cost(), "Unit cost");
                newQuantity = batch.quantity() + line.quantity();
            }
            var savedLine = new Transaction.Line(batch.id(), batch.name(), batch.batch(), line.quantity(), unitPrice);
            subtotal = subtotal.add(savedLine.total());
            lines.add(savedLine);
            stock.set(index, batch.withQuantity(newQuantity));
        }
        if (discount.compareTo(subtotal) > 0) {
            throw new IllegalArgumentException("Discount cannot exceed the subtotal.");
        }
        var receipt = new Transaction(data.nextTransaction(), kind, LocalDateTime.now(clock),
                contact, payment, operator, lines, subtotal, discount);
        var history = new ArrayList<>(data.transactions());
        history.add(receipt);
        persist(new PharmacyData(stock, data.suppliers(), data.customers(), history,
                data.nextStock(), data.nextSupplier(), data.nextCustomer(), data.nextTransaction() + 1));
        return receipt;
    }

    private void saveContacts(Directory directory, List<Contact> contacts, boolean added) {
        boolean supplier = directory == Directory.SUPPLIERS;
        persist(new PharmacyData(data.stock(), supplier ? contacts : data.suppliers(),
                supplier ? data.customers() : contacts, data.transactions(), data.nextStock(),
                data.nextSupplier() + (supplier && added ? 1 : 0),
                data.nextCustomer() + (!supplier && added ? 1 : 0), data.nextTransaction()));
    }

    private void persist(PharmacyData next) {
        try {
            store.save(next);
            data = next;
        } catch (IOException e) {
            throw new UncheckedIOException("Changes could not be saved. Check the data folder and try again.", e);
        }
    }

    private static int indexOfBatch(List<StockBatch> stock, int id) {
        for (int i = 0; i < stock.size(); i++) {
            if (stock.get(i).id() == id) {
                return i;
            }
        }
        throw new IllegalArgumentException("That stock batch is no longer available.");
    }

    private static int indexOfContact(List<Contact> contacts, int id) {
        for (int i = 0; i < contacts.size(); i++) {
            if (contacts.get(i).id() == id) {
                return i;
            }
        }
        throw new IllegalArgumentException("Select an available contact.");
    }

    private static String contactName(List<Contact> contacts, int id) {
        return contacts.get(indexOfContact(contacts, id)).name();
    }

    private static String required(String value, String field, int maxLength) {
        String text = optional(value, field, maxLength);
        if (text.isEmpty()) {
            throw new IllegalArgumentException(field + " is required.");
        }
        return text;
    }

    private static String optional(String value, String field, int maxLength) {
        String text = Objects.toString(value, "").strip();
        if (text.length() > maxLength) {
            throw new IllegalArgumentException(field + " must be " + maxLength + " characters or fewer.");
        }
        return text;
    }

    private static BigDecimal money(BigDecimal value, String field) {
        if (value == null || value.signum() < 0 || value.compareTo(new BigDecimal("1000000")) > 0) {
            throw new IllegalArgumentException(field + " must be between 0 and 1,000,000.");
        }
        try {
            return value.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            throw new IllegalArgumentException(field + " can have up to two decimal places.");
        }
    }
}
