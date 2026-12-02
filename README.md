# PharmaSync — Smart Pharmacy Management System

PharmaSync is a JavaFX desktop app for managing pharmacy stock in batches, recording supplier deliveries, and billing customers. This repository contains the PharmaSync lab submission by Shiven Bansal. PharmaSync was adapted from CareWare, originally developed by Vikum Kanishka.

## Run PharmaSync

Double-click **run.bat** in the project folder. It prepares and opens the Windows package from **PharmaSync-Windows.zip** in the project folder or its parent.

To run the package on its own, extract **PharmaSync-Windows.zip** and open **PharmaSync.exe**. Keep the executable, `app`, and `runtime` folders together. The package includes Java and JavaFX.

To run from the source code, use JDK 23 or newer (tested with JDK 26) and Maven:

```sh
mvn clean javafx:run
```

On first launch, create the store manager account with a username and a password of at least eight characters. For later visits, select **Manager** or **Cashier** on the sign-in screen and enter your credentials.

New cashiers can select **Register** on the sign-in screen. A manager can then open **Staff accounts** to approve or decline the request. Approved cashiers sign in with the username and password they chose. Managers can also use **Staff accounts → Add cashier** to set up an account directly.

A cashier can view inventory, maintain customer contacts and complete sales.

PharmaSync starts with example stock and transaction records when there is no existing data file. It records the selected payment method without contacting a payment processor.


## Suggested walkthrough

1. Open **Overview** and click **At or below reorder level** to show how the dashboard filters inventory.
2. Open **Receiving**, select **Northline Pharma**, and choose **Cetirizine 10 mg**. Enter a quantity and a unit cost, add the line, and save the delivery. Inventory increases by the quantity received.
3. Open **Checkout**, add a sellable batch, choose a customer or use **Walk-in**, and record the sale. Show the receipt and check that the stock decreased. Expired batches stay out of the checkout list.
4. Open **Transactions** and filter by sale or delivery. Open a record to export a text receipt or print it. Sign out and sign in using the **Cashier** tab to see how the available actions change.

## Code and storage

- `edu.icet.ui` builds the screens using standard JavaFX controls. JavaFX CSS handles appearance.
- `edu.icet.model` contains Java records for stock batches, contacts, and transactions.
- `PharmacyService` validates changes, calculates totals with `BigDecimal`, and updates stock and transaction history together.
- `AccountService` stores staff roles and salted password hashes in the data folder.
- `LocalStore` stores a versioned snapshot in `.pharmasync/pharmacy.bin` under the user home directory. It writes to a temporary file and atomically replaces the previous snapshot when the save succeeds. The file lock prevents two app instances from writing to the same file.

Existing local inventory and accounts are copied to the new data folder on the first launch after upgrading. The original files are kept as a backup.

No database setup or internet connection is needed after the app is packaged. This edition uses its own local data format. It does not import the original project's MySQL data. To use an independent data file when running from an IDE, pass `-Dpharmasync.data=/path/to/pharmacy.bin` as a JVM option.
