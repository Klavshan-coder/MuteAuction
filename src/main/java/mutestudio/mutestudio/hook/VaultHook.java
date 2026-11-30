package mutestudio.mutestudio.hook;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.ServicesManager;

public final class VaultHook implements EconomyProvider {

    private final ServicesManager services;
    private volatile Economy economy;

    public VaultHook(ServicesManager services) {
        this.services = services;
    }

    private Economy economy() {
        Economy current = economy;
        if (current != null) return current;
        RegisteredServiceProvider<Economy> registration = services.getRegistration(Economy.class);
        if (registration != null) economy = registration.getProvider();
        return economy;
    }

    public void reset() {
        economy = null;
    }

    @Override
    public boolean ready() {
        return economy() != null;
    }

    @Override
    public double balance(OfflinePlayer player) {
        Economy current = economy();
        return current == null ? 0 : current.getBalance(player);
    }

    @Override
    public boolean has(OfflinePlayer player, double amount) {
        Economy current = economy();
        return current != null && current.has(player, amount);
    }

    @Override
    public boolean withdraw(OfflinePlayer player, double amount) {
        Economy current = economy();
        return current != null && success(current.withdrawPlayer(player, amount));
    }

    @Override
    public boolean deposit(OfflinePlayer player, double amount) {
        Economy current = economy();
        return current != null && success(current.depositPlayer(player, amount));
    }

    private static boolean success(EconomyResponse response) {
        return response != null && response.transactionSuccess();
    }
}
