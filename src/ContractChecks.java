import java.util.*;
import java.util.concurrent.*;

public class ContractChecks {
    static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
    static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Expected a rejected operation");
    }
    static long total(PaymentService service) {
        var wallets = (List<?>)service.snapshot().get("wallets");
        return wallets.stream().mapToLong(w -> (Long)((Map<?,?>)w).get("balance")).sum();
    }
    static void bankContract(PaymentService.BankPort bank) {
        check(bank.settled(false), "A normal demo payment must settle");
        check(!bank.settled(true), "A simulated timeout must remain pending");
    }
    static void policyContract(PaymentService.PaymentPolicy policy) {
        rejects(() -> policy.check(new WalletDomain.Money(0)));
        policy.check(new WalletDomain.Money(100));
    }
    public static void main(String[] args) throws Exception {
        bankContract(new PaymentService.SimulatedBank());
        bankContract(timeout -> !timeout);
        policyContract(new PaymentService.PositiveAmount());
        policyContract(new PaymentService.ReviewLimit(new PaymentService.PositiveAmount()));
        boolean detected = false;
        try { bankContract(timeout -> true); } catch (AssertionError expected) { detected = true; }
        check(detected, "Contract suite must detect a substitutability violation");
        check(WalletDomain.Money.rupees("12.34").paise() == 1234, "Exact paise conversion");
        rejects(() -> WalletDomain.Money.rupees("1.234"));
        rejects(() -> new WalletDomain.Money(-1));
        rejects(() -> new WalletDomain.Vpa("invalid"));
        var service = new PaymentService();
        long initial = total(service);
        var amount = new WalletDomain.Money(10000);
        var first = service.pay("request-1", "maya@orbit", amount, "Test", false);
        var retry = service.pay("request-1", "maya@orbit", amount, "Test", false);
        check(first.id().equals(retry.id()), "Retry must reuse identity");
        rejects(() -> service.pay("request-1", "arjun@orbit", amount, "Test", false));
        rejects(() -> service.pay("too-much", "maya@orbit", new WalletDomain.Money(999999999), "", false));
        var pending = service.pay("request-2", "cafe@orbit", amount, "", true);
        check(pending.status() == WalletDomain.Status.PENDING, "Timeout stays pending");
        var settled = service.resolve(pending.id().value(), false);
        check(settled.status() == WalletDomain.Status.COMPLETED, "Retry settles");
        rejects(() -> service.resolve(pending.id().value(), false));
        service.resolve(first.id().value(), true);
        rejects(() -> service.resolve(first.id().value(), true));
        check(total(service) == initial, "Service transfers conserve funds");
        var a = new WalletDomain.Wallet("A", "aa@orbit", 100000);
        var b = new WalletDomain.Wallet("B", "bb@orbit", 100000);
        var pool = Executors.newFixedThreadPool(8);
        var futures = new ArrayList<Future<?>>();
        for (int i = 0; i < 8; i++) {
            final boolean direction = i % 2 == 0;
            futures.add(pool.submit(() -> {
                for (int j = 0; j < 1000; j++)
                    WalletDomain.Wallet.move(direction ? a : b, direction ? b : a, new WalletDomain.Money(1));
            }));
        }
        try { for (var f : futures) f.get(10, TimeUnit.SECONDS); }
        finally { pool.shutdownNow(); }
        check(a.balance() == 100000 && b.balance() == 100000, "Opposing transfers preserve balances");
        var small = new WalletDomain.Wallet("Small", "small@orbit", 100);
        var target = new WalletDomain.Wallet("Target", "target@orbit", 0);
        var debits = Executors.newFixedThreadPool(8);
        var wins = new java.util.concurrent.atomic.AtomicInteger();
        futures.clear();
        for (int i = 0; i < 30; i++) futures.add(debits.submit(() -> {
            try { WalletDomain.Wallet.move(small, target, new WalletDomain.Money(10)); wins.incrementAndGet(); }
            catch (IllegalArgumentException expected) {}
        }));
        try { for (var f : futures) f.get(10, TimeUnit.SECONDS); }
        finally { debits.shutdownNow(); }
        check(wins.get() == 10 && small.balance() == 0 && target.balance() == 100, "Concurrent debit cannot overdraw");
        System.out.println("All domain, recovery and concurrency checks passed.");
    }
}
