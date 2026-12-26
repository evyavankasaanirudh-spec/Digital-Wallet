import java.util.*;
import java.util.concurrent.locks.ReentrantLock;

final class WalletDomain {
    record Money(long paise) {
        Money { if (paise < 0) throw new IllegalArgumentException("Amount cannot be negative"); }
        static Money rupees(String text) {
            if (!text.matches("[0-9]{1,9}(\\.[0-9]{1,2})?")) throw new IllegalArgumentException("Enter a valid amount with up to two decimals");
            return new Money(new java.math.BigDecimal(text).movePointRight(2).longValueExact());
        }
    }
    record Vpa(String value) {
        Vpa {
            value = value.trim().toLowerCase(Locale.ROOT);
            if (!value.matches("[a-z0-9.]{2,40}@[a-z0-9]{2,20}")) throw new IllegalArgumentException("Enter a valid demo UPI address");
        }
    }
    record TransactionId(String value) {
        TransactionId { if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing transaction ID"); }
        static TransactionId create() { return new TransactionId(UUID.randomUUID().toString()); }
    }
    sealed interface TransactionType permits Transfer, Reversal {}
    record Transfer() implements TransactionType {}
    record Reversal() implements TransactionType {}
    enum Status { COMPLETED, PENDING, REVERSED, DECLINED }
    static final class Wallet {
        final Vpa address;
        final String name;
        final ReentrantLock lock = new ReentrantLock();
        private long balance;
        Wallet(String name, String address, long balance) {
            this.name = name; this.address = new Vpa(address); this.balance = new Money(balance).paise();
        }
        long balance() { lock.lock(); try { return balance; } finally { lock.unlock(); } }
        static void move(Wallet from, Wallet to, Money amount) {
            if (from == to || amount.paise() <= 0) throw new IllegalArgumentException("Choose a different recipient and a positive amount");
            Wallet first = from.address.value().compareTo(to.address.value()) < 0 ? from : to;
            Wallet second = first == from ? to : from;
            first.lock.lock(); second.lock.lock();
            try {
                if (from.balance < amount.paise()) throw new IllegalArgumentException("Insufficient wallet balance");
                long beforeFrom = from.balance, beforeTo = to.balance;
                long credited = Math.addExact(to.balance, amount.paise());
                from.balance -= amount.paise(); to.balance = credited;
                if (beforeFrom - from.balance != amount.paise() || to.balance - beforeTo != amount.paise())
                    throw new IllegalStateException("Transfer contract violated");
            } finally { second.lock.unlock(); first.lock.unlock(); }
        }
    }
    record Entry(TransactionId id, String from, String to, Money amount, String note,
                 Status status, String time, TransactionType type) {}
}
