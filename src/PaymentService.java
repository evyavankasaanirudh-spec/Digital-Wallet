import java.time.Instant;
import java.util.*;
import static java.util.Objects.requireNonNull;

final class PaymentService {
    // Contract for the demo adapter. A timeout returns false and leaves settlement pending.
    interface BankPort { boolean settled(boolean simulateTimeout); }
    static final class SimulatedBank implements BankPort {
        public boolean settled(boolean simulateTimeout) { return !simulateTimeout; }
    }
    interface PaymentObserver { void onChange(WalletDomain.Entry entry); }
    record Notice(String title, String detail, String time) {}
    // A policy rejects non-positive amounts and may reject additional amounts by its rules.
    interface PaymentPolicy { void check(WalletDomain.Money amount); }
    static final class PositiveAmount implements PaymentPolicy {
        public void check(WalletDomain.Money amount) {
            if (amount.paise() <= 0) throw new IllegalArgumentException("Amount must be greater than zero");
        }
    }
    // Decorates the base policy with an explainable demo review limit.
    record ReviewLimit(PaymentPolicy inner) implements PaymentPolicy {
        public void check(WalletDomain.Money amount) {
            inner.check(amount);
            if (amount.paise() > 5000000) throw new IllegalArgumentException("Demo review limit exceeded (₹50,000)");
        }
    }
    private final Map<String, WalletDomain.Wallet> wallets = new LinkedHashMap<>();
    private final Map<String, WalletDomain.Entry> requests = new LinkedHashMap<>();
    private final Map<String, String> fingerprints = new HashMap<>();
    private final List<Notice> notices = new ArrayList<>();
    private final List<PaymentObserver> observers = new ArrayList<>();
    private final BankPort bank;
    private final PaymentPolicy policy = new ReviewLimit(new PositiveAmount());
    PaymentService() { this(new SimulatedBank()); }
    PaymentService(BankPort bank) {
        this.bank = requireNonNull(bank);
        add("Alex Morgan", "alex@orbit", 1248500);
        add("Maya Patel", "maya@orbit", 835000);
        add("Arjun Rao", "arjun@orbit", 640000);
        add("Campus Café", "cafe@orbit", 152000);
        observers.add(e -> notices.add(0, new Notice("Payment " + e.status().name().toLowerCase(Locale.ROOT),
            e.from() + " → " + e.to(), e.time())));
    }
    private void add(String name, String vpa, long balance) {
        var wallet = new WalletDomain.Wallet(name, vpa, balance);
        wallets.put(vpa, wallet);
    }
    private WalletDomain.Wallet wallet(String address) {
        var w = wallets.get(new WalletDomain.Vpa(address).value());
        if (w == null) throw new IllegalArgumentException("Recipient is not in the demo directory");
        return w;
    }
    private void publish(WalletDomain.Entry e) {
        for (var observer : observers) observer.onChange(e);
    }
    // Serializes request identity and state transitions. Wallet.move orders the two wallet locks.
    synchronized WalletDomain.Entry pay(String key, String to, WalletDomain.Money amount, String note, boolean timeout) {
        if (key == null || key.isBlank() || key.length() > 100) throw new IllegalArgumentException("Invalid request reference");
        var from = wallet("alex@orbit");
        var recipient = wallet(to);
        policy.check(amount);
        if (from == recipient) throw new IllegalArgumentException("Choose a different recipient");
        if (note.length() > 80) throw new IllegalArgumentException("Note is too long");
        String fingerprint = recipient.address.value() + "|" + amount.paise() + "|" + note + "|" + timeout;
        if (requests.containsKey(key)) {
            if (!fingerprint.equals(fingerprints.get(key))) throw new IllegalArgumentException("Request reference already used for another payment");
            return requests.get(key);
        }
        boolean settled = bank.settled(timeout);
        if (settled) WalletDomain.Wallet.move(from, recipient, amount);
        else if (from.balance() < amount.paise()) throw new IllegalArgumentException("Insufficient wallet balance");
        var entry = new WalletDomain.Entry(WalletDomain.TransactionId.create(), from.address.value(),
            recipient.address.value(), amount, note, settled ? WalletDomain.Status.COMPLETED : WalletDomain.Status.PENDING,
            Instant.now().toString(), new WalletDomain.Transfer());
        requests.put(key, entry); fingerprints.put(key, fingerprint); publish(entry);
        return entry;
    }
    synchronized WalletDomain.Entry resolve(String id, boolean reverse) {
        String key = requests.entrySet().stream().filter(e -> e.getValue().id().value().equals(id))
            .map(Map.Entry::getKey).findFirst().orElseThrow(() -> new IllegalArgumentException("Transaction not found"));
        var old = requests.get(key);
        if (!reverse && old.status() == WalletDomain.Status.PENDING) {
            WalletDomain.Wallet.move(wallet(old.from()), wallet(old.to()), old.amount());
            var next = new WalletDomain.Entry(old.id(), old.from(), old.to(), old.amount(), old.note(),
                WalletDomain.Status.COMPLETED, Instant.now().toString(), old.type());
            requests.put(key, next); publish(next); return next;
        }
        if (reverse && old.status() == WalletDomain.Status.COMPLETED && old.type() instanceof WalletDomain.Transfer) {
            WalletDomain.Wallet.move(wallet(old.to()), wallet(old.from()), old.amount());
            var next = new WalletDomain.Entry(old.id(), old.from(), old.to(), old.amount(), old.note(),
                WalletDomain.Status.REVERSED, Instant.now().toString(), old.type());
            requests.put(key, next);
            var compensation = new WalletDomain.Entry(WalletDomain.TransactionId.create(), old.to(), old.from(),
                old.amount(), "Reversal of " + id, WalletDomain.Status.COMPLETED, Instant.now().toString(), new WalletDomain.Reversal());
            requests.put("reversal-" + id, compensation); publish(next); publish(compensation); return next;
        }
        throw new IllegalArgumentException("This transaction cannot be changed");
    }
    synchronized Map<String,Object> snapshot() {
        var people = wallets.values().stream().map(w -> Map.of("name", w.name, "vpa", w.address.value(), "balance", w.balance())).toList();
        var entries = new ArrayList<Map<String,Object>>();
        var list = new ArrayList<>(requests.values()); Collections.reverse(list);
        for (var e : list) entries.add(Map.of("id", e.id().value(), "from", e.from(), "to", e.to(),
            "amount", e.amount().paise(), "note", e.note(), "status", e.status().name(), "time", e.time(),
            "type", e.type() instanceof WalletDomain.Reversal ? "REVERSAL" : "TRANSFER"));
        var messages = notices.stream().map(n -> Map.of("title", n.title(), "detail", n.detail(), "time", n.time())).toList();
        return Map.of("wallets", people, "transactions", entries, "notices", messages);
    }
}
