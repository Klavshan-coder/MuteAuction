package mutestudio.mutestudio.hook;

import net.milkbowl.vault.economy.Economy;
import net.milkbowl.vault.economy.EconomyResponse;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.RegisteredServiceProvider;

public final class VaultHook {

    private Object economy;

    public boolean setup() {
        economy = null;
        try {
            if (!Bukkit.getPluginManager().isPluginEnabled("Vault")) return false;
            RegisteredServiceProvider<Economy> rsp = Bukkit.getServicesManager().getRegistration(Economy.class);
            if (rsp != null) economy = rsp.getProvider();
        } catch (Throwable ignored) {
            economy = null;
        }
        return economy != null;
    }

    public boolean ready() {
        return economy != null || setup();
    }

    public double balance(OfflinePlayer p) {
        if (!ready()) return 0;
        try {
            return ((Economy) economy).getBalance(p);
        } catch (Throwable t) {
            return 0;
        }
    }

    public boolean has(OfflinePlayer p, double amount) {
        if (!ready()) return false;
        try {
            return ((Economy) economy).has(p, amount);
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean withdraw(OfflinePlayer p, double amount) {
        if (!ready()) return false;
        try {
            EconomyResponse r = ((Economy) economy).withdrawPlayer(p, amount);
            return r != null && r.transactionSuccess();
        } catch (Throwable t) {
            return false;
        }
    }

    public boolean deposit(OfflinePlayer p, double amount) {
        if (!ready()) return false;
        try {
            EconomyResponse r = ((Economy) economy).depositPlayer(p, amount);
            return r != null && r.transactionSuccess();
        } catch (Throwable t) {
            return false;
        }
    }
}
