
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

enum TransactionType {
    BUY,
    SELL
}

class Transaction {
    private final LocalDate date;
    private final String ticker;
    private final TransactionType type;
    private final int quantity;
    private final BigDecimal localPrice;
    private final String currency;

    public Transaction(LocalDate date, String ticker, TransactionType type,
                       int quantity, BigDecimal localPrice, String currency) {
        this.date = date;
        this.ticker = ticker;
        this.type = type;
        this.quantity = quantity;
        this.localPrice = localPrice;
        this.currency = currency;
    }

    public LocalDate getDate() { return date; }
    public String getTicker() { return ticker; }
    public TransactionType getType() { return type; }
    public int getQuantity() { return quantity; }
    public BigDecimal getLocalPrice() { return localPrice; }
    public String getCurrency() { return currency; }
}

class Position {
    private int shares;
    private BigDecimal netUsd;

    public Position() {
        this.shares = 0;
        this.netUsd = BigDecimal.ZERO;
    }

    public int getShares() { return shares; }
    public BigDecimal getNetUsd() { return netUsd; }

    public void buy(int qty, BigDecimal usdAmount) {
        shares += qty;
        netUsd = netUsd.add(usdAmount);
    }

    public boolean sell(int qty, BigDecimal usdAmount) {
        if (shares < qty) {
            return false;
        }
        shares -= qty;
        netUsd = netUsd.subtract(usdAmount);
        return true;
    }
}

class ExchangeRateProvider {
    private final Map<String, Map<LocalDate, BigDecimal>> rates = new HashMap<>();

    public void addRate(String currency, LocalDate date, BigDecimal rateToUsd) {
        rates.computeIfAbsent(currency, k -> new HashMap<>())
                .put(date, rateToUsd);
    }

    public BigDecimal getRate(String currency, LocalDate date) {
        Map<LocalDate, BigDecimal> currencyRates = rates.get(currency);
        if (currencyRates == null || !currencyRates.containsKey(date)) {
            throw new IllegalArgumentException(
                    "Missing FX rate for " + currency + " on " + date
            );
        }
        return currencyRates.get(date);
    }
}

class PortfolioService {

    public Map<String, Position> process(
            List<Transaction> transactions,
            ExchangeRateProvider fxProvider) {

        Map<String, Position> portfolio = new HashMap<>();

        for (Transaction tx : transactions) {
            BigDecimal rate = fxProvider.getRate(tx.getCurrency(), tx.getDate());

            BigDecimal usdAmount = tx.getLocalPrice()
                    .multiply(BigDecimal.valueOf(tx.getQuantity()))
                    .multiply(rate);

            Position position = portfolio.computeIfAbsent(
                    tx.getTicker(), k -> new Position()
            );

            if (tx.getType() == TransactionType.BUY) {
                position.buy(tx.getQuantity(), usdAmount);
            } else {
                boolean success = position.sell(tx.getQuantity(), usdAmount);
                if (!success) {
                    System.err.println(
                            "ERROR: Short sell blocked for " + tx.getTicker()
                    );
                }
            }
        }
        return portfolio;
    }
}

class ReportPrinter {

    public static void print(Map<String, Position> portfolio) {
        System.out.println("=== Portfolio Report (USD) ===");

        for (Map.Entry<String, Position> entry : portfolio.entrySet()) {
            Position p = entry.getValue();
            if (p.getShares() > 0) {
                System.out.println(
                        entry.getKey() +
                                " | Shares: " + p.getShares() +
                                " | Net USD: " +
                                p.getNetUsd().setScale(2, RoundingMode.HALF_UP)
                );
            }
        }
    }
}

public class Main {
    public static void main(String[] args) {

        ExchangeRateProvider fxProvider = new ExchangeRateProvider();
        fxProvider.addRate("EUR", LocalDate.of(2024, 1, 10), new BigDecimal("1.10"));
        fxProvider.addRate("GBP", LocalDate.of(2024, 1, 12), new BigDecimal("1.25"));

        List<Transaction> transactions = List.of(
                new Transaction(
                        LocalDate.of(2024, 1, 10),
                        "AAPL",
                        TransactionType.BUY,
                        10,
                        new BigDecimal("150"),
                        "EUR"
                ),
                new Transaction(
                        LocalDate.of(2024, 1, 12),
                        "AAPL",
                        TransactionType.SELL,
                        5,
                        new BigDecimal("155"),
                        "GBP"
                )
        );

        PortfolioService service = new PortfolioService();
        Map<String, Position> portfolio =
                service.process(transactions, fxProvider);

        ReportPrinter.print(portfolio);
    }
}
