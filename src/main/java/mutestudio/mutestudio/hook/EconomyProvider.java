package mutestudio.mutestudio.hook;

import org.bukkit.OfflinePlayer;

public interface EconomyProvider {

    EconomyProvider NONE = new EconomyProvider() {
        @Override
        public boolean ready() {
            return false;
        }

        @Override
        public double balance(OfflinePlayer player) {
            return 0;
        }

        @Override
        public boolean has(OfflinePlayer player, double amount) {
            return false;
        }

        @Override
        public boolean withdraw(OfflinePlayer player, double amount) {
            return false;
        }

        @Override
        public boolean deposit(OfflinePlayer player, double amount) {
            return false;
        }
    };

    boolean ready();

    double balance(OfflinePlayer player);

    boolean has(OfflinePlayer player, double amount);

    boolean withdraw(OfflinePlayer player, double amount);

    boolean deposit(OfflinePlayer player, double amount);
}
